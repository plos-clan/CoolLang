package org.plos.edu.lang.modules

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SpeechStatus(val ready: Boolean, val hint: String) {
    INITIALIZING(false, "正在初始化语音合成服务"),
    READY(true, "语音引擎已就绪"),
    VOICE_MISSING(false, "当前引擎缺少该语言发音数据，请在语音设置中切换引擎或下载语音包"),
    UNAVAILABLE(false, "未检测到可用的系统 TTS 服务"),
}

data class TtsEngineOption(
    val packageName: String,
    val label: String,
    val isActive: Boolean = false,
)

data class UtteranceRequest(
    val text: String,
    val localeTag: String,
    val rate: Float,
    val utteranceTag: String = "",
)

data class SpeechCallbacks(
    val onNormal: (String) -> Unit,
    val onSlow: (String) -> Unit,
)

abstract class SpeechEngine {
    abstract val status: StateFlow<SpeechStatus>
    abstract val engines: StateFlow<List<TtsEngineOption>>
    abstract val finishedTag: SharedFlow<String>

    abstract fun configure(localeTag: String, enginePkg: String)

    abstract fun refreshCatalog()

    abstract fun speak(request: UtteranceRequest)

    abstract fun stop()

    abstract fun release()
}

private class EngineSession(
    context: Context,
    val requestedPkg: String?,
    val autoPromote: Boolean,
    onInit: (EngineSession, Int) -> Unit,
) {
    var ready: Boolean = false
    var boundPkg: String = ""
    var boundTag: String = ""
    private var closed: Boolean = false

    val tts: TextToSpeech = if (requestedPkg != null) {
        TextToSpeech(
            context,
            { code -> if (!closed) onInit(this, code) },
            requestedPkg,
        )
    } else {
        TextToSpeech(context) { code ->
            if (!closed) onInit(this, code)
        }
    }

    fun close() {
        if (closed) return
        closed = true
        ready = false
        boundTag = ""
        tts.stop()
        tts.shutdown()
    }
}

@Singleton
class SystemSpeechEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : SpeechEngine() {
    private val statusState = MutableStateFlow(SpeechStatus.INITIALIZING)
    private val enginesState = MutableStateFlow(emptyList<TtsEngineOption>())
    private val finishedEvents = MutableSharedFlow<String>(
        extraBufferCapacity = 8,
    )
    private var currentTag: String = ""
    private var requestedPkg: String? = null
    private var activeSession: EngineSession? = null

    override val status: StateFlow<SpeechStatus> = statusState.asStateFlow()
    override val engines: StateFlow<List<TtsEngineOption>> =
        enginesState.asStateFlow()
    override val finishedTag: SharedFlow<String> =
        finishedEvents.asSharedFlow()

    override fun configure(localeTag: String, enginePkg: String) {
        currentTag = localeTag
        val session = activeSession
        if (enginePkg != requestedPkg || session == null) {
            requestedPkg = enginePkg
            bindSession(enginePkg.ifBlank { null }, enginePkg.isBlank())
            return
        }
        if (!session.ready) return
        if (session.boundTag == localeTag &&
            statusState.value == SpeechStatus.READY
        ) {
            return
        }
        applyVoice(session, localeTag, allowDefer = true)
    }

    override fun refreshCatalog() {
        val prefPkg = requestedPkg ?: return
        val session = activeSession
        if (session == null || !session.ready) {
            bindSession(prefPkg.ifBlank { null }, prefPkg.isBlank())
            return
        }
        val installed = runCatching { session.tts.engines }.getOrNull()
            .orEmpty()
        val sysDefault = session.tts.defaultEngine.orEmpty()
        val preferred = resolveTargetPkg(installed, sysDefault)
        if (preferred.isNotEmpty() && preferred != session.boundPkg) {
            bindSession(preferred, autoPromote = false)
            return
        }
        publishEngines(installed, session.boundPkg)
        if (currentTag.isNotEmpty()) {
            applyVoice(session, currentTag, allowDefer = false)
        }
    }

    override fun speak(request: UtteranceRequest) {
        val cleanText = stripStressMarks(request.text)
        if (cleanText.isBlank()) return
        currentTag = request.localeTag
        val session = activeSession ?: return
        if (!session.ready) return
        val needsBind = session.boundTag != request.localeTag ||
            statusState.value != SpeechStatus.READY
        if (needsBind &&
            !applyVoice(session, request.localeTag, allowDefer = false)
        ) {
            return
        }
        session.tts.setSpeechRate(request.rate)
        val utteranceId = request.utteranceTag.ifEmpty {
            "utt_${System.nanoTime()}"
        }
        session.tts.speak(
            cleanText,
            TextToSpeech.QUEUE_FLUSH,
            null,
            utteranceId,
        )
    }

    override fun stop() {
        activeSession?.tts?.stop()
    }

    override fun release() {
        activeSession?.close()
        activeSession = null
    }

    private fun bindSession(targetPkg: String?, autoPromote: Boolean) {
        activeSession?.close()
        statusState.value = SpeechStatus.INITIALIZING
        activeSession = EngineSession(
            context = context,
            requestedPkg = targetPkg,
            autoPromote = autoPromote,
            onInit = ::onSessionInitialized,
        )
    }

    private fun onSessionInitialized(session: EngineSession, resultCode: Int) {
        if (session !== activeSession) {
            session.close()
            return
        }
        if (resultCode != TextToSpeech.SUCCESS) {
            if (session.requestedPkg != null) {
                bindSession(null, autoPromote = false)
            } else {
                session.close()
                activeSession = null
                statusState.value = SpeechStatus.UNAVAILABLE
            }
            return
        }
        val installed = runCatching { session.tts.engines }.getOrNull()
            .orEmpty()
        val sysDefault = session.tts.defaultEngine.orEmpty()
        val actualPkg = session.requestedPkg ?: sysDefault
        val chosenPkg = resolveTargetPkg(installed, sysDefault)
        if (session.autoPromote &&
            chosenPkg.isNotEmpty() &&
            chosenPkg != actualPkg
        ) {
            bindSession(chosenPkg, autoPromote = false)
            return
        }
        session.boundPkg = actualPkg
        session.ready = true
        publishEngines(installed, actualPkg)
        attachProgressListener(session.tts)
        if (currentTag.isNotEmpty()) {
            applyVoice(session, currentTag, allowDefer = true)
        }
    }

    private fun publishEngines(
        installed: List<TextToSpeech.EngineInfo>,
        activePkg: String,
    ) {
        enginesState.value = installed.map { info ->
            TtsEngineOption(
                packageName = info.name,
                label = info.label,
                isActive = info.name == activePkg,
            )
        }
    }

    private fun resolveTargetPkg(
        installed: List<TextToSpeech.EngineInfo>,
        sysDefault: String,
    ): String {
        val prefPkg = requestedPkg.orEmpty()
        if (prefPkg.isNotBlank() && installed.any { it.name == prefPkg }) {
            return prefPkg
        }
        val ranked = installed.minByOrNull { enginePriority(it.name) }
        return ranked?.name ?: sysDefault
    }

    private fun enginePriority(pkg: String): Int {
        val lower = pkg.lowercase(Locale.ROOT)
        return when {
            "edge_tts" in lower -> 0
            "edgetts" in lower -> 1
            "hayaitts" in lower || "voxsherpa" in lower -> 2
            "sherpa" in lower || "piper" in lower || "k2fsa" in lower -> 3
            pkg == "com.google.android.tts" -> 4
            else -> 5
        }
    }

    private fun attachProgressListener(activeTts: TextToSpeech) {
        val listener = object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                if (!utteranceId.isNullOrEmpty()) {
                    finishedEvents.tryEmit(utteranceId)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (!utteranceId.isNullOrEmpty()) {
                    finishedEvents.tryEmit(utteranceId)
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (!utteranceId.isNullOrEmpty()) {
                    finishedEvents.tryEmit(utteranceId)
                }
            }
        }
        activeTts.setOnUtteranceProgressListener(listener)
    }

    private fun applyVoice(
        session: EngineSession,
        localeTag: String,
        allowDefer: Boolean,
    ): Boolean {
        val locale = Locale.forLanguageTag(localeTag)
        val availability = runCatching {
            session.tts.setLanguage(locale)
        }.getOrDefault(TextToSpeech.ERROR)
        val voices = runCatching { session.tts.voices }.getOrNull()
        val bestVoice = selectHighestQualityVoice(voices, locale)
        val voiceOk = bestVoice != null && runCatching {
            session.tts.setVoice(bestVoice)
        }.getOrDefault(TextToSpeech.ERROR) == TextToSpeech.SUCCESS
        if (availability >= TextToSpeech.LANG_AVAILABLE || voiceOk) {
            session.boundTag = localeTag
            statusState.value = SpeechStatus.READY
            return true
        }
        session.boundTag = ""
        val transient = availability == TextToSpeech.ERROR_SERVICE ||
            availability == TextToSpeech.ERROR_NOT_INSTALLED_YET ||
            (voices.isNullOrEmpty() && availability == TextToSpeech.ERROR)
        statusState.value = if (allowDefer && transient) {
            SpeechStatus.INITIALIZING
        } else {
            SpeechStatus.VOICE_MISSING
        }
        return false
    }

    private fun stripStressMarks(raw: String): String {
        if (raw.indexOf('\u0301') < 0) return raw
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch != '\u0301') sb.append(ch)
        }
        return sb.toString()
    }

    private fun canonicalLang(code: String): String {
        val lower = code.lowercase(Locale.ROOT)
        return if (lower == "in") "id" else lower
    }

    private fun selectHighestQualityVoice(
        allVoices: Set<Voice>?,
        targetLocale: Locale,
    ): Voice? {
        if (allVoices.isNullOrEmpty()) return null
        val targetLang = canonicalLang(targetLocale.language)
        val targetCountry = targetLocale.country
        val candidates = allVoices.filter { v ->
            canonicalLang(v.locale.language) == targetLang &&
                !v.features.contains("notInstalled")
        }
        return candidates.maxWithOrNull(
            compareBy<Voice> { v ->
                targetCountry.isEmpty() ||
                    v.locale.country.equals(targetCountry, ignoreCase = true)
            }
                .thenBy { it.quality }
                .thenBy { -it.latency },
        )
    }
}
