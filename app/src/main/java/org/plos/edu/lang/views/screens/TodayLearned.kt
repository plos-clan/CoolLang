package org.plos.edu.lang.views.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.plos.edu.lang.engine.LearnedTodayItem
import org.plos.edu.lang.engine.RootId
import org.plos.edu.lang.engine.RootOverview
import org.plos.edu.lang.engine.TodayStudyKind
import org.plos.edu.lang.repository.LanguageWorkspace
import org.plos.edu.lang.views.model.InspectorScope
import org.plos.edu.lang.views.model.MainViewModel
import org.plos.edu.lang.views.widgets.AppIcon
import org.plos.edu.lang.views.widgets.AudioPlayButton
import org.plos.edu.lang.views.widgets.COMPACT_TOP_BAR_HEIGHT
import org.plos.edu.lang.views.widgets.FamiliarityRing
import org.plos.edu.lang.views.widgets.InlineSensesText
import org.plos.edu.lang.views.widgets.ObserveNoticeSnackbar
import org.plos.edu.lang.views.widgets.SpeechCallbacks
import org.plos.edu.lang.views.widgets.SpokenVariantsRow
import org.plos.edu.lang.views.widgets.SymbolIcon
import org.plos.edu.lang.views.widgets.TopBarTitle
import org.plos.edu.lang.views.widgets.WordSensesBlock

private data class TodaySection(
    val kind: TodayStudyKind,
    val expanded: Boolean,
    val items: List<LearnedTodayItem>,
)

private data class TodayListEnv(
    val workspace: LanguageWorkspace,
    val trackRootIds: Set<RootId>,
    val expandedUnitIds: Set<String>,
    val speech: SpeechCallbacks,
)

private data class TodayRowActions(
    val onToggleSection: (TodayStudyKind) -> Unit,
    val onToggleUnit: (String) -> Unit,
    val onInspect: (RootOverview, InspectorScope) -> Unit,
)

@Composable
fun TodayLearned(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val workspace = state.workspace ?: return
    DisposableEffect(Unit) {
        onDispose { viewModel.speech.stop() }
    }
    val speech = remember(viewModel) {
        SpeechCallbacks(
            onNormal = viewModel.speech::speakNormal,
            onSlow = viewModel.speech::speakSlow,
        )
    }
    val trackRootIds = remember(workspace.activeTrack.rootIds) {
        workspace.activeTrack.rootIds.toHashSet()
    }
    var collapsedKinds by remember {
        mutableStateOf(emptySet<TodayStudyKind>())
    }
    var expandedUnitIds by remember { mutableStateOf(emptySet<String>()) }
    val allItems = workspace.learnedToday
    val sections = remember(allItems, collapsedKinds) {
        val grouped = allItems.groupBy { it.kind }
        TodayStudyKind.entries.mapNotNull { kind ->
            val list = grouped[kind].orEmpty()
            if (list.isEmpty()) {
                null
            } else {
                TodaySection(kind, kind !in collapsedKinds, list)
            }
        }
    }
    val env = TodayListEnv(workspace, trackRootIds, expandedUnitIds, speech)
    val actions = TodayRowActions(
        onToggleSection = { kind ->
            collapsedKinds = if (kind in collapsedKinds) {
                collapsedKinds - kind
            } else {
                collapsedKinds + kind
            }
        },
        onToggleUnit = { uid ->
            expandedUnitIds = if (uid in expandedUnitIds) {
                expandedUnitIds - uid
            } else {
                expandedUnitIds + uid
            }
        },
        onInspect = viewModel::inspectRoot,
    )
    val snackbarHost = remember { SnackbarHostState() }
    ObserveNoticeSnackbar(state.activeNotice, snackbarHost, viewModel)
    Scaffold(
        topBar = { TodayTopBar(allItems.size, onBack) },
        snackbarHost = { SnackbarHost(snackbarHost) },
    ) { innerPadding ->
        val bodyMod = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        TodayListViewport(bodyMod, sections, env, actions)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodayTopBar(totalCount: Int, onBack: () -> Unit) {
    TopAppBar(
        expandedHeight = COMPACT_TOP_BAR_HEIGHT,
        title = { TopBarTitle("今日所学") },
        navigationIcon = {
            IconButton(onClick = onBack) { SymbolIcon(AppIcon.BACK) }
        },
        actions = {
            if (totalCount > 0) {
                Text(
                    text = "共 $totalCount 词",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 16.dp),
                )
            }
        },
    )
}

@Composable
private fun TodayListViewport(
    modifier: Modifier,
    sections: List<TodaySection>,
    env: TodayListEnv,
    actions: TodayRowActions,
) {
    if (sections.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = "今日暂未开始学习词条",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
        .copy(alpha = 0.45f)
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        for (section in sections) {
            todaySectionEntries(section, env, dividerColor, actions)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.todaySectionEntries(
    section: TodaySection,
    env: TodayListEnv,
    dividerColor: Color,
    actions: TodayRowActions,
) {
    stickyHeader(key = "hdr_${section.kind.name}") {
        TodayGroupHeader(section) { actions.onToggleSection(section.kind) }
    }
    if (!section.expanded) return
    val divMod = Modifier.padding(start = 48.dp)
    items(
        items = section.items,
        key = { "${section.kind.name}_${it.unit.id.value}" },
    ) { item ->
        val uid = item.unit.id.value
        val isExpanded = uid in env.expandedUnitIds
        TodayExpandableRow(item, isExpanded, env, actions)
        HorizontalDivider(
            thickness = 0.5.dp,
            color = dividerColor,
            modifier = divMod,
        )
    }
}

@Composable
private fun TodayGroupHeader(
    section: TodaySection,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val chevron = if (section.expanded) AppIcon.EXPAND else AppIcon.COLLAPSED
    val rowMod = Modifier
        .fillMaxWidth()
        .background(scheme.surfaceContainerLow)
        .clickable(onClick = onToggle)
        .padding(start = 14.dp, end = 16.dp, top = 9.dp, bottom = 9.dp)
    Column {
        Row(
            modifier = rowMod,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SymbolIcon(
                icon = chevron,
                modifier = Modifier.size(20.dp),
                tint = scheme.onSurfaceVariant,
            )
            Text(
                text = section.kind.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "${section.items.size}",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = scheme.outlineVariant)
    }
}

@Composable
private fun TodayExpandableRow(
    item: LearnedTodayItem,
    expanded: Boolean,
    env: TodayListEnv,
    actions: TodayRowActions,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TodaySummaryRow(item, expanded, env) {
            actions.onToggleUnit(item.unit.id.value)
        }
        if (expanded) {
            TodayExpandedBody(item, env, actions)
        }
    }
}

@Composable
private fun TodaySummaryRow(
    item: LearnedTodayItem,
    expanded: Boolean,
    env: TodayListEnv,
    onToggle: () -> Unit,
) {
    val mastery = env.workspace.mastery
    val unit = item.unit
    val rootId = item.root.id
    val rowMod = Modifier
        .fillMaxWidth()
        .heightIn(min = 46.dp)
        .clickable(onClick = onToggle)
        .padding(start = 16.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)
    Row(
        modifier = rowMod,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FamiliarityRing(
            stage = mastery.stageOf(rootId),
            ratio = mastery.familiarityOf(rootId),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = unit.headword,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        val fillMod = Modifier.weight(1f)
        if (!expanded) {
            Spacer(modifier = Modifier.width(10.dp))
            InlineSensesText(senses = unit.senses, modifier = fillMod)
        } else if (unit.phoneticHint.isNotEmpty()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = unit.phoneticHint,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                modifier = fillMod,
            )
        } else {
            Spacer(modifier = fillMod)
        }
        Spacer(modifier = Modifier.width(6.dp))
        AudioPlayButton(
            text = unit.headword,
            callbacks = env.speech,
            diameter = 32.dp,
        )
    }
}

@Composable
private fun TodayExpandedBody(
    item: LearnedTodayItem,
    env: TodayListEnv,
    actions: TodayRowActions,
) {
    val scheme = MaterialTheme.colorScheme
    val mastery = env.workspace.mastery
    val unit = item.unit
    val root = item.root
    val rootId = root.id
    val firstEx = unit.examples.firstOrNull()
    val openDetail = {
        val overview = RootOverview(
            root = root,
            members = item.familyMembers,
            stage = mastery.stageOf(rootId),
            disposition = mastery.dispositionOf(rootId),
            stabilityDays = mastery.stabilityOf(rootId),
            familiarityRatio = mastery.familiarityOf(rootId),
        )
        val scope = if (rootId in env.trackRootIds) {
            InspectorScope.IN_TRACK
        } else {
            InspectorScope.OUTSIDE_TRACK
        }
        actions.onInspect(overview, scope)
    }
    val detailMod = Modifier
        .fillMaxWidth()
        .padding(start = 48.dp, end = 16.dp, bottom = 10.dp)
    val btnPad = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
    Column(
        modifier = detailMod,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SpokenVariantsRow(unit.variantForms, unit.styleBadge)
        WordSensesBlock(senses = unit.senses, prominent = false)
        if (firstEx != null) {
            Text(
                text = firstEx.text,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
            )
            if (firstEx.meaning.isNotEmpty()) {
                Text(
                    text = firstEx.meaning,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(
                onClick = openDetail,
                contentPadding = btnPad,
                modifier = Modifier.height(28.dp),
            ) {
                Text(
                    text = "词条详情",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
