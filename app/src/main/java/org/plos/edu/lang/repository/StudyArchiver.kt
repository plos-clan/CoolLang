package org.plos.edu.lang.repository

import androidx.room.withTransaction
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.plos.edu.lang.Constants
import org.plos.edu.lang.database.CardStateEntity
import org.plos.edu.lang.database.MainDatabase
import org.plos.edu.lang.database.PassageEntity
import org.plos.edu.lang.database.PassageLineEntity
import org.plos.edu.lang.database.ReadingProgressEntity
import org.plos.edu.lang.database.ReviewLogEntity
import org.plos.edu.lang.database.TrackEntity
import org.plos.edu.lang.database.WordDispositionEntity
import org.plos.edu.lang.engine.ArchivedPassageDto
import org.plos.edu.lang.engine.ArchivedPassageLineDto
import org.plos.edu.lang.engine.CustomTrackDto
import org.plos.edu.lang.engine.DailyTotalCap
import org.plos.edu.lang.engine.LangCode
import org.plos.edu.lang.engine.LanguageProfile
import org.plos.edu.lang.engine.LearnerPreferences
import org.plos.edu.lang.engine.NewWordOrder
import org.plos.edu.lang.engine.ProgressArchive
import org.plos.edu.lang.engine.RetentionTarget
import org.plos.edu.lang.engine.SegmentedSentence
import org.plos.edu.lang.engine.StudyPacePlan
import org.plos.edu.lang.engine.TrackId
import org.plos.edu.lang.modules.DataStoreManager

@Singleton
class StudyArchiver @Inject constructor(
    private val database: MainDatabase,
    private val dataStore: DataStoreManager,
    private val packPersistence: PackPersistence,
) : ArchiveGateway() {
    private val dao = database.studyDao()
    private val codec: ArchiveCodec = packPersistence.codec

    override suspend fun importLanguagePackJson(
        rawJson: String,
    ): LanguageProfile = withContext(Dispatchers.IO) {
        val payload = codec.decodeLanguagePack(rawJson)
        val profile = packPersistence.persistImportedPack(payload)
        dataStore.setLanguage(profile.code)
        profile
    }

    override suspend fun exportProgressJson(): String =
        withContext(Dispatchers.IO) {
            val prefs = dataStore.current()
            val states = dao.loadAllCardStates().map(CardStateEntity::toDto)
            val logs = dao.loadAllReviewLogs().map(ReviewLogEntity::toDto)
            val dispositions = dao.loadAllWordDispositions()
                .map(WordDispositionEntity::toDto)
            val customTracks = dao.loadAllCustomTracks().map { tr ->
                CustomTrackDto(
                    langCode = tr.langCode,
                    id = tr.id,
                    title = tr.title,
                    rootIds = CsvCodec.decode(tr.rootIdsCsv),
                )
            }
            val customPassages = exportCustomPassages()
            val bookmarks = dao.loadAllReadingProgress()
                .map(ReadingProgressEntity::toDto)
            val trackMap = prefs.trackByLang.entries.associate { (k, v) ->
                k.value to v.value
            }
            val orderMap = prefs.orderByTrack.mapValues { it.value.tag }
            val archive = ProgressArchive(
                exportedAtMs = System.currentTimeMillis(),
                activeLang = prefs.activeLang.value,
                appTheme = prefs.appTheme,
                retention = prefs.retention.value,
                dailyNewLimit = prefs.dailyNewLimit,
                dailyTotalLimit = prefs.dailyTotalCap.rawLimit,
                speechRate = prefs.speechRate,
                autoPlayAudio = prefs.autoPlayAudio,
                ttsEnginePkg = prefs.ttsEnginePkg,
                activeTracks = trackMap,
                trackOrders = orderMap,
                shuffleSeed = prefs.shuffleSeed,
                cardStates = states,
                reviewLogs = logs,
                dispositions = dispositions,
                customTracks = customTracks,
                customPassages = customPassages,
                readingBookmarks = bookmarks,
            )
            codec.encodeProgress(archive)
        }

    override suspend fun importProgressJson(
        rawJson: String,
    ) = withContext(Dispatchers.IO) {
        val archive = codec.decodeProgress(rawJson)
        val stateEntities = archive.cardStates.map(CardStateEntity::fromDto)
        val logEntities = archive.reviewLogs.map(ReviewLogEntity::fromDto)
        val dispositionEntities = archive.dispositions
            .map(WordDispositionEntity::fromDto)
        val trackEntities = archive.customTracks.mapIndexed { idx, dto ->
            TrackEntity.custom(
                langCode = dto.langCode,
                id = dto.id,
                title = dto.title,
                rootIdsCsv = CsvCodec.encode(dto.rootIds),
            ).copy(sortOrder = 100 + idx)
        }
        val passageEntities = archive.customPassages.mapIndexed { idx, dto ->
            PassageEntity(
                langCode = dto.langCode,
                id = dto.id,
                title = dto.title,
                levelTag = dto.levelTag,
                sceneSummary = dto.sceneSummary,
                isCustom = true,
                sortOrder = 1000 + idx,
            )
        }
        val lineEntities = archive.customPassages.flatMap { p ->
            p.lines.map { l ->
                PassageLineEntity.custom(
                    langCode = p.langCode,
                    passageId = p.id,
                    lineIndex = l.lineIndex,
                    item = SegmentedSentence(l.speaker, l.text),
                )
            }
        }
        val bookmarkEntities = archive.readingBookmarks
            .map(ReadingProgressEntity::fromDto)
        database.withTransaction {
            for (p in archive.customPassages) {
                dao.removePassageLines(p.langCode, p.id)
            }
            dao.upsertTracks(trackEntities)
            dao.upsertPassages(passageEntities)
            dao.upsertPassageLines(lineEntities)
            dao.upsertReadingProgressList(bookmarkEntities)
            dao.upsertCardStates(stateEntities)
            dao.upsertWordDispositions(dispositionEntities)
            dao.insertReviewLogs(logEntities)
        }
        restorePreferences(archive)
    }

    private suspend fun exportCustomPassages(): List<ArchivedPassageDto> {
        val passages = dao.loadCustomPassages()
        if (passages.isEmpty()) return emptyList()
        val linesByKey = dao.loadCustomPassageLines().groupBy {
            "${it.langCode}|${it.passageId}"
        }
        return passages.map { p ->
            val key = "${p.langCode}|${p.id}"
            val sortedLines = linesByKey[key]
                .orEmpty()
                .sortedBy { it.lineIndex }
                .map { l ->
                    ArchivedPassageLineDto(l.lineIndex, l.speaker, l.text)
                }
            ArchivedPassageDto(
                langCode = p.langCode,
                id = p.id,
                title = p.title,
                levelTag = p.levelTag,
                sceneSummary = p.sceneSummary,
                lines = sortedLines,
            )
        }
    }

    private suspend fun restorePreferences(archive: ProgressArchive) {
        val safeRet = RetentionTarget(archive.retention.coerceIn(0.75, 0.96))
        val restoredTracks = archive.activeTracks
            .filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
            .map { (k, v) -> LangCode(k) to TrackId(v) }
            .toMap()
        val restoredOrders = archive.trackOrders
            .filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
            .mapValues { (_, v) -> NewWordOrder.fromTag(v) }
        val pace = StudyPacePlan.of(
            retention = safeRet,
            dailyNewLimit = archive.dailyNewLimit,
            dailyTotalCap = DailyTotalCap.fromStored(archive.dailyTotalLimit),
        )
        val rawLang = archive.activeLang.ifBlank { Constants.DEFAULT_LANG }
        val restoredPrefs = LearnerPreferences(
            activeLang = LangCode(rawLang),
            appTheme = archive.appTheme,
            retention = pace.retention,
            dailyNewLimit = pace.dailyNewLimit,
            dailyTotalCap = pace.dailyTotalCap,
            speechRate = archive.speechRate.coerceIn(0.6f, 1.3f),
            autoPlayAudio = archive.autoPlayAudio,
            ttsEnginePkg = archive.ttsEnginePkg,
            trackByLang = restoredTracks,
            orderByTrack = restoredOrders,
            shuffleSeed = archive.shuffleSeed,
        )
        dataStore.restoreAll(restoredPrefs)
    }
}
