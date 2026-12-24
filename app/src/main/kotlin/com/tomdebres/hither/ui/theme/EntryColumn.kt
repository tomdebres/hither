package com.tomdebres.hither.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.tomdebres.hither.R
import com.tomdebres.hither.ui.components.EntryLift
import com.tomdebres.hither.ui.components.HitherIcons
import com.tomdebres.hither.ui.components.LocalEntryLift

/**
 * Where something is typed (H2's X4; tvOS's `EntryColumn`): one centred column [Metrics.EntryWidth] wide, as the Apple
 * TV app's sign-in screens are. Hither's mark small ([mark], [Metrics.EntryMark] wide), the [title], a line of help
 * ([detail]); the [fields] (`EntryField`s, each with its error as red words under it); then the [action]: the screen's
 * one prominent button and what went wrong with it under it ([EntryProblem]). The family's sign-in, Jellyfin's and
 * Emby's, and the approver's use it.
 *
 * - Pinned at its top ([top] from the content's top) and growing down: an error appearing under a field moves what is
 *   under it, never what is above it (the polish audit's item 7). It scrolls as focus moves when it is taller than the
 *   screen (an error under every field, many servers found), so focus always reaches its foot.
 * - [lift]: the keyboard lift the page is on (`liftAboveKeyboard`), handed to the fields so the open one stays above the
 *   keyboard.
 */
@Composable
fun EntryColumn(
    title: String,
    lift: EntryLift,
    modifier: Modifier = Modifier,
    mark: Boolean = true,
    top: Dp = 0.dp,
    titleTag: String = "heading",
    detail: String? = null,
    detailTag: String = "$titleTag detail",
    fields: (@Composable ColumnScope.() -> Unit)? = null,
    action: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalEntryLift provides lift) {
        Box(modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.padding(top = top, bottom = Metrics.BottomMargin).width(Metrics.EntryWidth).testTag("entry column"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (mark) {
                    Image(
                        painterResource(R.drawable.hither_logo_stacked),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier.width(Metrics.EntryMark).testTag("wordmark"),
                    )
                    Spacer(Modifier.height(20.dp))
                }
                BasicText(
                    title,
                    style = HitherType.Title.copy(color = Tokens.Text, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth().semantics { heading() }.testTag(titleTag),
                )
                if (detail != null) {
                    Spacer(Modifier.height(8.dp))
                    BasicText(
                        detail,
                        style = HitherType.Body.copy(color = Tokens.TextSecondary, textAlign = TextAlign.Center),
                        modifier = Modifier.fillMaxWidth().testTag(detailTag),
                    )
                }
                if (fields != null) {
                    Spacer(Modifier.height(20.dp))
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = fields)
                }
                Spacer(Modifier.height(20.dp))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), content = action)
            }
        }
    }
}

/**
 * What went wrong, in words, under what it is about (tvOS's `EntryProblem`; the review's F8: errors drawn as form rows
 * looked like controls): red ([Tokens.ErrorText], 5.4:1), nothing behind them, at the start of the column.
 */
@Composable
fun EntryProblem(text: String, tag: String, modifier: Modifier = Modifier) {
    BasicText(
        text,
        style = HitherType.Body.copy(color = Tokens.ErrorText),
        modifier = modifier.fillMaxWidth().padding(horizontal = Metrics.EntryFieldInset).testTag(tag),
    )
}

/** A quiet line among the fields ("Checking the server…"): grey, at the field's words' inset. */
@Composable
fun EntryNote(text: String, tag: String, modifier: Modifier = Modifier) {
    BasicText(
        text,
        style = HitherType.Body.copy(color = Tokens.TextSecondary),
        modifier = modifier.fillMaxWidth().padding(horizontal = Metrics.EntryFieldInset).testTag(tag),
    )
}

/**
 * A choice among an [EntryColumn]'s fields (DECISIONS 417, 418; tvOS's `EntryRow`): the column's width and a field's height, its
 * [icon] and [title] at the start, [value] (a server's address, "With a code") quieter at the end, then a chevron,
 * as it goes on to another step. A plain button in all else, grown with focus as little as a list's row ([RowFocusScale]). [busy]: "Checking the server…" in the value's place, focus kept.
 */
@Composable
fun EntryRow(icon: ImageVector, title: String, onClick: () -> Unit, modifier: Modifier = Modifier, value: String? = null, busy: Boolean = false) {
    val click = rememberTvClick(onClick, busy = busy, scale = RowFocusScale)
    var focused by remember { mutableStateOf(false) }
    val quiet = if (focused) Tokens.FieldFocusedPrompt else Tokens.TextSecondary
    Button(
        onClick = click.onClick,
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.then(click.modifier),
        scale = ButtonDefaults.scale(focusedScale = 1f),
        contentPadding = PaddingValues(horizontal = Metrics.EntryFieldInset, vertical = 8.dp),
        interactionSource = click.interaction,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(12.dp))
        // The title gives way first: two servers can share a name, not an address. A second line at a larger font size (419).
        Text(title, style = HitherType.Body, maxLines = if (LocalDensity.current.fontScale > 1f) 2 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        val words = if (busy) stringResource(R.string.sign_in_checking) else value
        if (words != null) {
            Spacer(Modifier.width(12.dp))
            Text(words, style = HitherType.Body, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Icon(HitherIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize), tint = quiet)
    }
}
