package dev.android.anotheriptvplayer.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.android.anotheriptvplayer.data.CatalogTextSearch
import dev.android.anotheriptvplayer.data.sameCategoryName
import dev.android.anotheriptvplayer.ui.components.TvSafeSearchField
import dev.android.anotheriptvplayer.ui.theme.SmartersAccent
import dev.android.anotheriptvplayer.ui.theme.SmartersAccentSoft
import dev.android.anotheriptvplayer.ui.theme.SmartersSurface

/**
 * Lets the user reorder Live TV categories (e.g. pin one to the top).
 *
 * Search narrows the list, and every row shows its real position in the full
 * order: tap the number and type a new one to jump there, so a category far
 * down the list needs no repeated presses. Top / Up / Down buttons remain and
 * work with a Fire TV remote.
 *
 * [displayNames] is the order currently shown. [savedOrder] is what is
 * stored; any saved name with no matching category (a provider rename) is
 * listed at the bottom as "not found" so it can be removed by hand.
 */
@Composable
fun CategoryOrderDialog(
    displayNames: List<String>,
    savedOrder: List<String>,
    onSave: (List<String>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val missing = savedOrder.filter { saved -> displayNames.none { it.sameCategoryName(saved) } }

    // Keep not-found names in the saved list so they stay put until removed.
    fun commit(display: List<String>) = onSave(display + missing)

    fun move(from: Int, to: Int) {
        val updated = displayNames.toMutableList()
        updated.add(to, updated.removeAt(from))
        commit(updated)
    }

    var query by remember { mutableStateOf("") }
    // Index in the full order of the row whose number is being edited.
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    val visible = remember(displayNames, query) {
        displayNames.withIndex().filter { query.isBlank() || CatalogTextSearch.matches(query, it.value) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SmartersSurface,
            modifier = Modifier
                .fillMaxWidth(0.7f)
                .fillMaxHeight(0.92f),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Category order",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Text(
                    text = "Search for a category, tap its number and type where it should go, " +
                        "or use the arrows. The order is kept when channels refresh. If your " +
                        "provider renames a category it drops to the end and its old name " +
                        "appears below as not found; move the renamed one yourself and remove " +
                        "the old name.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
                SortSearchField(value = query, onValueChange = { query = it })
                LazyColumn(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                    items(visible, key = { it.index }) { (index, name) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (editingIndex == index) {
                                PositionField(
                                    current = index + 1,
                                    onDone = { target ->
                                        if (target != null) {
                                            val to = (target - 1).coerceIn(0, displayNames.lastIndex)
                                            if (to != index) move(index, to)
                                        }
                                        editingIndex = null
                                    },
                                )
                            } else {
                                Text(
                                    text = "${index + 1}",
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier
                                        .width(56.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .clickable { editingIndex = index }
                                        .padding(vertical = 8.dp),
                                )
                            }
                            Text(
                                text = name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp),
                            )
                            IconButton(enabled = index > 0, onClick = { move(index, 0) }) {
                                Icon(Icons.Default.VerticalAlignTop, contentDescription = "Move to top")
                            }
                            IconButton(enabled = index > 0, onClick = { move(index, index - 1) }) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up")
                            }
                            IconButton(
                                enabled = index < displayNames.lastIndex,
                                onClick = { move(index, index + 1) },
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down")
                            }
                        }
                    }
                    if (query.isNotBlank() && visible.isEmpty()) {
                        item {
                            Text(
                                text = "No categories match",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    }
                    if (missing.isNotEmpty() && query.isBlank()) {
                        item {
                            Text(
                                text = "Not found in current channels",
                                style = MaterialTheme.typography.labelMedium,
                                color = SmartersAccentSoft,
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                            )
                        }
                        itemsIndexed(missing) { _, name ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { onSave(savedOrder.filterNot { it == name }) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove")
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onReset) { Text("Reset order") }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = onDismiss) { Text("Done") }
                }
            }
        }
    }
}

@Composable
private fun SortSearchField(value: String, onValueChange: (String) -> Unit) {
    TvSafeSearchField(
        value = value,
        onValueChange = onValueChange,
        placeholder = "Search categories",
        verticalPadding = 10.dp,
    )
}

/** Number box that takes focus with its text selected; Done applies the new position. */
@Composable
private fun PositionField(current: Int, onDone: (Int?) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var value by remember {
        mutableStateOf(TextFieldValue(current.toString(), TextRange(0, current.toString().length)))
    }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    BasicTextField(
        value = value,
        onValueChange = { new -> value = new.copy(text = new.text.filter(Char::isDigit).take(4)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.labelLarge.copy(
            color = Color.White,
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focusManager.clearFocus()
            onDone(value.text.toIntOrNull())
        }),
        modifier = Modifier
            .width(56.dp)
            .focusRequester(focusRequester)
            .clip(RoundedCornerShape(8.dp))
            .border(2.dp, SmartersAccent, RoundedCornerShape(8.dp))
            .padding(vertical = 8.dp),
    )
}
