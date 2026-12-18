package com.avramenko.tableapp.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.avramenko.tableapp.R
import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.domain.TableLimits
import com.avramenko.tableapp.ui.TableAppTheme
import com.avramenko.tableapp.ui.selectedCellColors
import com.avramenko.tableapp.ui.userMessage

private val RowNumberWidth = 56.dp
private val CellHeight = 48.dp

/** Keeps a one-column table from stretching across the whole tablet. */
private val MaxCellWidth = 240.dp

/** Material's "arrow back", drawn here because the icon sets are a separate library and this is the only icon. */
private val BackArrow = ImageVector.Builder(
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
    autoMirror = true,
).path(fill = SolidColor(Color.Black)) {
    moveTo(20f, 11f)
    horizontalLineTo(7.83f)
    lineToRelative(5.59f, -5.59f)
    lineTo(12f, 4f)
    lineToRelative(-8f, 8f)
    lineToRelative(8f, 8f)
    lineToRelative(1.41f, -1.41f)
    lineTo(7.83f, 13f)
    horizontalLineTo(20f)
    close()
}.build()

/** The next page is requested when fewer rows than this are left below the last visible one. */
private const val PREFETCH_DISTANCE = 20

/** Collects the [viewModel] state; [onBack] leaves the screen, also after the table was replaced. */
@Composable
fun TableScreen(
    viewModel: TableViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    TableScreen(
        state = state,
        onBack = onBack,
        onCellClick = viewModel::onCellClick,
        onCellDoubleClick = viewModel::onCellDoubleClick,
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::retry,
        onEditTextChange = viewModel::onEditTextChange,
        onEditConfirm = viewModel::onEditConfirm,
        onEditDismiss = viewModel::onEditDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TableScreen(
    state: TableUiState,
    onBack: () -> Unit,
    onCellClick: (CellPosition) -> Unit,
    onCellDoubleClick: (CellPosition) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onEditTextChange: (String) -> Unit,
    onEditConfirm: () -> Unit,
    onEditDismiss: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.table_title, state.table.rowCount, state.table.columnCount))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = BackArrow,
                            contentDescription = stringResource(R.string.table_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            val error = state.error
            when {
                state.rows.isEmpty() && state.isLoading ->
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                state.rows.isEmpty() && error != null ->
                    LoadError(error, onRetry, modifier = Modifier.align(Alignment.Center).padding(24.dp))
                else -> TableContent(state, onCellClick, onCellDoubleClick, onLoadMore, onRetry)
            }
        }
    }

    if (state.tableLost) {
        AlertDialog(
            onDismissRequest = onBack,
            text = { Text(stringResource(R.string.error_not_found)) },
            confirmButton = {
                TextButton(onClick = onBack) { Text(stringResource(android.R.string.ok)) }
            },
        )
    }

    state.editing?.let { edit ->
        EditCellDialog(edit, onEditTextChange, onEditConfirm, onEditDismiss)
    }
}

@Composable
private fun TableContent(
    state: TableUiState,
    onCellClick: (CellPosition) -> Unit,
    onCellDoubleClick: (CellPosition) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    val listState = rememberLazyListState()
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val loadedCount = state.rows.size
    // Restarts after every page, so a list that is still near its end asks for one more page.
    LaunchedEffect(listState, loadedCount) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { lastVisible ->
                if (loadedCount - lastVisible < PREFETCH_DISTANCE) currentOnLoadMore()
            }
    }

    val columnCount = state.table.columnCount
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = RowNumberWidth + MaxCellWidth * columnCount)
                .fillMaxWidth(),
        ) {
            Row(modifier = Modifier.fillMaxWidth().height(CellHeight)) {
                HeaderCell(stringResource(R.string.table_row_number_header), Modifier.width(RowNumberWidth))
                repeat(columnCount) { column ->
                    HeaderCell(('A' + column).toString(), Modifier.weight(1f))
                }
            }

            LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                items(count = state.rows.size, key = { it }) { index ->
                    TableRow(index, state.rows[index], state.selected, onCellClick, onCellDoubleClick)
                }
                val error = state.error
                if (error != null || state.isLoading) {
                    item(key = "footer") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (error != null) LoadError(error, onRetry) else CircularProgressIndicator()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableRow(
    rowIndex: Int,
    cells: List<String>,
    selected: Set<CellPosition>,
    onCellClick: (CellPosition) -> Unit,
    onCellDoubleClick: (CellPosition) -> Unit,
) {
    val selectedColors = selectedCellColors()
    Row(modifier = Modifier.fillMaxWidth().height(CellHeight)) {
        HeaderCell((rowIndex + 1).toString(), Modifier.width(RowNumberWidth))
        cells.forEachIndexed { column, text ->
            val position = CellPosition(rowIndex, column)
            val isSelected = position in selected
            Cell(
                text = text,
                modifier = Modifier.weight(1f),
                container = if (isSelected) selectedColors.container else Color.Transparent,
                content = if (isSelected) selectedColors.content else Color.Unspecified,
                onClick = { onCellClick(position) },
                onDoubleClick = { onCellDoubleClick(position) },
            )
        }
    }
}

/** The row-number column and the letters on top. */
@Composable
private fun HeaderCell(text: String, modifier: Modifier = Modifier) {
    Cell(
        text = text,
        modifier = modifier,
        container = MaterialTheme.colorScheme.surfaceVariant,
        content = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun Cell(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = Color.Transparent,
    content: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    onClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(container)
            .border(Dp.Hairline, MaterialTheme.colorScheme.outlineVariant)
            .then(
                if (onClick != null) {
                    Modifier.combinedClickable(onClick = onClick, onDoubleClick = onDoubleClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = content,
            fontWeight = fontWeight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LoadError(error: TableError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = error.userMessage(),
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onRetry) {
            Text(stringResource(R.string.table_retry))
        }
    }
}

/** Edits one cell; Save is also the keyboard's Done. Everything is disabled while the server call runs. */
@Composable
private fun EditCellDialog(
    edit: CellEdit,
    onTextChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Keeps the cursor and the IME composition in the field, so the cursor can start after the text
    // (a plain String field starts before it); the text itself always comes from the ViewModel.
    var field by remember { mutableStateOf(TextFieldValue(edit.text, TextRange(edit.text.length))) }
    val focusRequester = remember { FocusRequester() }
    // Also after a failed save: the field was disabled meanwhile and lost the focus and the keyboard.
    LaunchedEffect(edit.isSaving) {
        if (!edit.isSaving) focusRequester.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.edit_title, ('A' + edit.position.column).toString(), edit.position.row + 1))
        },
        text = {
            OutlinedTextField(
                value = field.copy(text = edit.text),
                onValueChange = {
                    field = it
                    onTextChange(it.text)
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                enabled = !edit.isSaving,
                isError = edit.error != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm() }),
                supportingText = {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            edit.error?.let { Text(it.userMessage()) }
                        }
                        Text(stringResource(R.string.edit_counter, edit.text.length, TableLimits.MAX_CELL_LENGTH))
                    }
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !edit.isSaving) {
                if (edit.isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.edit_save))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !edit.isSaving) {
                Text(stringResource(R.string.edit_cancel))
            }
        },
    )
}

@Composable
private fun TableScreenPreview(state: TableUiState) {
    TableAppTheme {
        TableScreen(
            state = state,
            onBack = {},
            onCellClick = {},
            onCellDoubleClick = {},
            onLoadMore = {},
            onRetry = {},
            onEditTextChange = {},
            onEditConfirm = {},
            onEditDismiss = {},
        )
    }
}

@Preview(name = "Table", device = Devices.TABLET)
@Composable
private fun TableScreenDataPreview() {
    TableScreenPreview(
        TableUiState(
            table = Table(id = "preview", rowCount = 1000, columnCount = 6),
            rows = List(30) { row -> List(6) { column -> "${'a' + column}${row + 1}" } },
            selected = setOf(CellPosition(1, 1), CellPosition(2, 4), CellPosition(3, 4)),
        ),
    )
}

@Preview(name = "First load", device = Devices.TABLET)
@Composable
private fun TableScreenLoadingPreview() {
    TableScreenPreview(
        TableUiState(table = Table(id = "preview", rowCount = 1000, columnCount = 6), isLoading = true),
    )
}
