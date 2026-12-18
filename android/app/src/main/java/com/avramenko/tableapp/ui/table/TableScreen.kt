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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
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
import com.avramenko.tableapp.ui.TableAppTheme
import com.avramenko.tableapp.ui.selectedCellColors
import com.avramenko.tableapp.ui.userMessage

private val RowNumberWidth = 56.dp
private val CellHeight = 48.dp

/** Keeps a one-column table from stretching across the whole tablet. */
private val MaxCellWidth = 240.dp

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
        onLoadMore = viewModel::loadMore,
        onRetry = viewModel::retry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TableScreen(
    state: TableUiState,
    onBack: () -> Unit,
    onCellClick: (CellPosition) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.table_title, state.table.rowCount, state.table.columnCount))
                },
                navigationIcon = {
                    // A text arrow: the Material icons library would be a dependency for this one glyph.
                    IconButton(onClick = onBack) {
                        val description = stringResource(R.string.table_back)
                        Text(
                            text = "←",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.clearAndSetSemantics { contentDescription = description },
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
                else -> TableContent(state, onCellClick, onLoadMore, onRetry)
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
}

@Composable
private fun TableContent(
    state: TableUiState,
    onCellClick: (CellPosition) -> Unit,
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
                    TableRow(index, state.rows[index], state.selected, onCellClick)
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
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(container)
            .border(Dp.Hairline, MaterialTheme.colorScheme.outlineVariant)
            .then(if (onClick != null) Modifier.combinedClickable(onClick = onClick) else Modifier)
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

@Composable
private fun TableScreenPreview(state: TableUiState) {
    TableAppTheme {
        TableScreen(state = state, onBack = {}, onCellClick = {}, onLoadMore = {}, onRetry = {})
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
