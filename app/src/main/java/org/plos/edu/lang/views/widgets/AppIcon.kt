package org.plos.edu.lang.views.widgets

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.plos.edu.lang.R
import org.plos.edu.lang.views.model.MainViewModel
import org.plos.edu.lang.views.model.NoticeSpec

val COMPACT_TOP_BAR_HEIGHT: Dp = 52.dp

enum class AppIcon(@DrawableRes val resId: Int) {
    BOLT(R.drawable.ic_sym_bolt),
    STORIES(R.drawable.ic_sym_stories),
    INSIGHTS(R.drawable.ic_sym_insights),
    LEXICON(R.drawable.ic_sym_lexicon),
    EXPAND(R.drawable.ic_sym_expand_more),
    COLLAPSED(R.drawable.ic_sym_chevron_right),
    SORT(R.drawable.ic_sym_sort),
    TUNE(R.drawable.ic_sym_tune),
    BACK(R.drawable.ic_sym_back),
    FAMILIAR(R.drawable.ic_sym_familiar),
    HISTORY(R.drawable.ic_sym_history),
    VOLUME(R.drawable.ic_sym_volume),
    PLAY(R.drawable.ic_sym_play),
    PAUSE(R.drawable.ic_sym_pause),
    ADD(R.drawable.ic_sym_add),
    SEARCH(R.drawable.ic_sym_search),
    CLOSE(R.drawable.ic_sym_close),
    CHECK(R.drawable.ic_sym_check),
    LANGUAGE(R.drawable.ic_sym_language),
    FOLDER(R.drawable.ic_sym_folder),
    THEME(R.drawable.ic_sym_theme),
    TODAY(R.drawable.ic_sym_today),
    BACKUP(R.drawable.ic_sym_backup),
    RESTORE(R.drawable.ic_sym_restore),
    SPARK(R.drawable.ic_sym_spark),
    BOOKMARK(R.drawable.ic_sym_bookmark),
    BOOKMARK_FILLED(R.drawable.ic_sym_bookmark_filled),
}

@Composable
fun SymbolIcon(
    icon: AppIcon,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Icon(
        painter = painterResource(id = icon.resId),
        contentDescription = null,
        modifier = modifier,
        tint = tint,
    )
}

@Composable
fun TopBarTitle(text: String) {
    val titleStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = 17.5.sp,
        lineHeight = 23.sp,
    )
    Text(
        text = text,
        style = titleStyle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreenTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        expandedHeight = COMPACT_TOP_BAR_HEIGHT,
        title = { TopBarTitle(title) },
        navigationIcon = {
            IconButton(onClick = onBack) { SymbolIcon(AppIcon.BACK) }
        },
        actions = actions,
    )
}

@Composable
fun NoticeSnackbarHost(
    notice: NoticeSpec?,
    viewModel: MainViewModel,
) {
    val hostState = remember { SnackbarHostState() }
    LaunchedEffect(notice?.id) {
        if (notice != null) {
            hostState.currentSnackbarData?.dismiss()
            val undoKind = notice.undoKind
            val actionLabel = if (undoKind != null) "撤回" else null
            val result = hostState.showSnackbar(
                message = notice.message,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && undoKind != null) {
                viewModel.performNoticeUndo(undoKind)
            }
            viewModel.clearNotice(notice.id)
        }
    }
    SnackbarHost(hostState = hostState) { data ->
        key(data) { SwipeableSnackbar(data) }
    }
}

@Composable
private fun SwipeableSnackbar(data: SnackbarData) {
    val dismissState = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {},
        onDismiss = { value ->
            if (value != SwipeToDismissBoxValue.Settled) data.dismiss()
        },
    ) {
        Snackbar(snackbarData = data)
    }
}

@Composable
fun RoundCheckDot(checked: Boolean, disabled: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val bg = when {
        disabled -> scheme.surfaceContainerHigh
        checked -> scheme.primary
        else -> Color.Transparent
    }
    val border = if (checked || disabled) null else {
        BorderStroke(1.5.dp, scheme.outline)
    }
    Surface(
        color = bg,
        contentColor = scheme.onPrimary,
        shape = CircleShape,
        border = border,
        modifier = Modifier.size(20.dp),
    ) {
        if (checked) {
            Box(contentAlignment = Alignment.Center) {
                SymbolIcon(AppIcon.CHECK, Modifier.size(14.dp))
            }
        }
    }
}

@Composable
fun CompactTextAction(
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val color = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        Color.Unspecified
    }
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        modifier = Modifier.height(28.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}
