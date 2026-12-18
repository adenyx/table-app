package com.avramenko.tableapp.ui.table

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.domain.TableRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Zero-based. */
data class CellPosition(val row: Int, val column: Int)

data class TableUiState(
    val table: Table,
    /** The rows loaded so far, in order. */
    val rows: List<List<String>> = emptyList(),
    /** Green cells: client-only, never sent to the server. */
    val selected: Set<CellPosition> = emptySet(),
    val isLoading: Boolean = false,
    /** The last page failed to load; [TableViewModel.retry] clears it. */
    val error: TableError? = null,
    /** The server has replaced this table with a newer one: the screen tells the user and goes back. */
    val tableLost: Boolean = false,
)

class TableViewModel(table: Table, private val repository: TableRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(TableUiState(table))
    val uiState: StateFlow<TableUiState> = _uiState.asStateFlow()

    /** An empty page means there are no more rows, whatever the row count says. */
    private var endReached = false

    init {
        loadMore()
    }

    /** Appends the next page. Does nothing while loading, after an error (see [retry]) or once everything is loaded. */
    fun loadMore() {
        val state = _uiState.value
        val allLoaded = endReached || state.rows.size >= state.table.rowCount
        if (state.isLoading || state.error != null || state.tableLost || allLoaded) return

        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            try {
                val page = repository.getRows(state.table.id, offset = state.rows.size)
                endReached = page.isEmpty()
                _uiState.update { it.copy(rows = it.rows + page, isLoading = false) }
            } catch (e: TableError.NotFound) {
                _uiState.update { it.copy(isLoading = false, tableLost = true) }
            } catch (e: TableError) {
                _uiState.update { it.copy(isLoading = false, error = e) }
            }
        }
    }

    fun retry() {
        _uiState.update { it.copy(error = null) }
        loadMore()
    }

    fun onCellClick(position: CellPosition) {
        _uiState.update {
            it.copy(selected = if (position in it.selected) it.selected - position else it.selected + position)
        }
    }
}
