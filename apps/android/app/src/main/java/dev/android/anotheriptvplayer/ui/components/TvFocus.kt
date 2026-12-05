package dev.android.anotheriptvplayer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.android.anotheriptvplayer.data.CatalogTextSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.android.anotheriptvplayer.ui.theme.SmartersAccent
import dev.android.anotheriptvplayer.ui.theme.SmartersAccentSoft

/**
 * Clickable that draws a visible border and slight zoom while it holds D-pad
 * focus (Fire TV / Android TV remote). On touch devices focus never lands on
 * it, so phones look unchanged.
 */
fun Modifier.tvClickable(shape: Shape, onClick: () -> Unit): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        // Scale outside the clip, otherwise the clip cuts off the grown border.
        .scale(if (focused) 1.06f else 1f)
        .clip(shape)
        .then(if (focused) Modifier.border(3.dp, SmartersAccentSoft, shape) else Modifier)
        // Before `clickable` so it observes the focus `clickable` enables.
        .onFocusChanged { focused = it.isFocused }
        .clickable(onClick = onClick)
}

/**
 * Adds a visible D-pad focus border to an existing focusable/clickable
 * composable (such as Material [Button], [OutlinedButton], or
 * [NavigationBarItem]) without duplicating its click handler.
 */
fun Modifier.tvFocusBorder(
    shape: Shape,
    borderColor: Color = SmartersAccentSoft,
    width: Dp = 3.dp,
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .then(if (focused) Modifier.border(width, borderColor, shape) else Modifier)
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
}

/**
 * Clickable row/pill highlight for D-pad focus without scaling layout bounds
 * (used for section headers, episode rows, picker rows, and search chips).
 */
fun Modifier.tvRowClickable(
    shape: Shape = RoundedCornerShape(10.dp),
    onClick: () -> Unit,
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .clip(shape)
        .then(
            if (focused) {
                Modifier
                    .background(SmartersAccent.copy(alpha = 0.28f), shape)
                    .border(2.dp, SmartersAccentSoft, shape)
            } else {
                Modifier
            },
        )
        .onFocusChanged { focused = it.isFocused }
        .clickable(onClick = onClick)
}

/**
 * Search field that stays D-pad-safe on Fire TV / Android TV while still
 * opening the keyboard in one tap on phones.
 *
 * When not actively editing, it renders as a focusable pill rather than a
 * live [BasicTextField] so D-pad Up/Down/Left/Right can move onto and past it
 * without opening the soft keyboard or trapping directional navigation inside
 * the IME. Clicking (tap or D-pad Center) enters editing mode and focuses the
 * inner [BasicTextField]; Back, IME Search/Done, or D-pad Up/Down exits back
 * to normal navigation.
 */
@Composable
fun TvSafeSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = Color.White.copy(alpha = 0.14f),
    textColor: Color = Color.White,
    placeholderColor: Color = Color.White.copy(alpha = 0.6f),
    iconColor: Color = Color.White.copy(alpha = 0.7f),
    clearContentDescription: String = "Clear search",
    verticalPadding: Dp = 8.dp,
    onSubmit: (() -> Unit)? = null,
) {
    var editing by remember { mutableStateOf(false) }
    var restorePillFocus by remember { mutableStateOf(false) }
    var pendingMove by remember { mutableStateOf<FocusDirection?>(null) }
    val pillFocus = remember { FocusRequester() }
    val inputFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(editing) {
        if (!editing) {
            if (restorePillFocus) {
                restorePillFocus = false
                runCatching { pillFocus.requestFocus() }
            }
            pendingMove?.let { dir ->
                pendingMove = null
                focusManager.moveFocus(dir)
            }
        }
    }

    if (editing) {
        var hadFocus by remember { mutableStateOf(false) }
        BackHandler {
            keyboard?.hide()
            restorePillFocus = true
            editing = false
        }
        LaunchedEffect(Unit) {
            runCatching { inputFocus.requestFocus() }
            keyboard?.show()
        }

        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = textColor),
                cursorBrush = SolidColor(textColor),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        onSubmit?.invoke()
                        keyboard?.hide()
                        restorePillFocus = true
                        editing = false
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .focusRequester(inputFocus)
                    .onFocusChanged { state ->
                        if (state.isFocused) {
                            hadFocus = true
                        } else if (hadFocus) {
                            editing = false
                        }
                    }
                    .onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (ev.key) {
                            Key.DirectionDown -> {
                                keyboard?.hide()
                                restorePillFocus = true
                                pendingMove = FocusDirection.Down
                                editing = false
                                true
                            }
                            Key.DirectionUp -> {
                                keyboard?.hide()
                                restorePillFocus = true
                                pendingMove = FocusDirection.Up
                                editing = false
                                true
                            }
                            Key.Escape -> {
                                keyboard?.hide()
                                restorePillFocus = true
                                editing = false
                                true
                            }
                            else -> false
                        }
                    },
                decorationBox = { inner ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(containerColor)
                            .border(2.dp, SmartersAccentSoft, shape)
                            .padding(horizontal = 14.dp, vertical = verticalPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (value.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = placeholderColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            inner()
                        }
                    }
                },
            )
            if (value.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier
                        .size(36.dp)
                        .tvFocusBorder(CircleShape, width = 2.dp),
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = clearContentDescription,
                        tint = textColor.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    } else {
        var focused by remember { mutableStateOf(false) }
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .focusRequester(pillFocus)
                    .clip(shape)
                    .background(containerColor)
                    .then(
                        if (focused) Modifier.border(2.dp, SmartersAccentSoft, shape)
                        else Modifier,
                    )
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { editing = true }
                    .padding(horizontal = 14.dp, vertical = verticalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = value.ifEmpty { placeholder },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (value.isEmpty()) placeholderColor else textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (value.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier
                        .size(36.dp)
                        .tvFocusBorder(CircleShape, width = 2.dp),
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = clearContentDescription,
                        tint = textColor.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** State returned by [rememberSteppedSearchQuery]. */
data class SteppedSearchState(
    val activeQuery: String,
    val commitNow: () -> Unit,
)

/**
 * Tracks an active search query that only updates once [rawQuery] reaches
 * [CatalogTextSearch.STEPPED_SEARCH_MIN_CHARS] (4) and then every
 * [CatalogTextSearch.STEPPED_SEARCH_STEP] (2) characters (`4, 6, 8, 10, ...`).
 */
@Composable
fun rememberSteppedSearchQuery(
    rawQuery: String,
    vararg keys: Any?,
): SteppedSearchState {
    var activeQuery by remember(*keys) { mutableStateOf("") }
    LaunchedEffect(rawQuery, *keys) {
        val next = CatalogTextSearch.nextSteppedQuery(rawQuery, activeQuery)
        if (next != activeQuery) {
            activeQuery = next
        }
    }
    return SteppedSearchState(
        activeQuery = activeQuery,
        commitNow = {
            val trimmed = rawQuery.trim()
            activeQuery = if (trimmed.length >= CatalogTextSearch.STEPPED_SEARCH_MIN_CHARS) trimmed else ""
        },
    )
}

/**
 * Runs a potentially heavy catalog filter on [Dispatchers.Default] so typing
 * or D-pad navigation stays responsive on large playlists.
 */
@Composable
fun <T> rememberAsyncFiltered(
    vararg keys: Any?,
    initial: List<T> = emptyList(),
    filterBlock: () -> List<T>,
): List<T> {
    val state by produceState(initialValue = initial, keys = keys) {
        value = withContext(Dispatchers.Default) { filterBlock() }
    }
    return state
}
