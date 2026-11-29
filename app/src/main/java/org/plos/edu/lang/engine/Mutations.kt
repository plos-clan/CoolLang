package org.plos.edu.lang.engine

enum class TrackMembershipOp { ADD, REMOVE }

data class CustomPassageDraft(
    val langCode: LangCode,
    val title: String,
    val rawBody: String,
    val editId: PassageId? = null,
)

data class CustomTrackDraft(
    val langCode: LangCode,
    val title: String,
    val initialRootIds: List<RootId> = emptyList(),
)

data class TrackWordsMutation(
    val langCode: LangCode,
    val trackId: TrackId,
    val rootIds: Collection<RootId>,
    val op: TrackMembershipOp,
)

data class ExtractCommitSpec(
    val targetTrackId: TrackId?,
    val newTitle: String,
    val rootIds: List<RootId>,
)

sealed interface PreferenceMutation {
    data class Theme(val value: String) : PreferenceMutation
    data class StudyPace(val plan: StudyPacePlan) : PreferenceMutation
    data class TrackWordOrder(
        val trackKey: String,
        val order: NewWordOrder,
    ) : PreferenceMutation
    data object ReshuffleNewWords : PreferenceMutation
    data class SpeechRate(val rate: Float) : PreferenceMutation
    data class AutoPlayAudio(val enabled: Boolean) : PreferenceMutation
    data class TtsEngine(val pkg: String) : PreferenceMutation
}
