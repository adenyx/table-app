package com.avramenko.tableapp.ui.table

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.domain.TableLimits
import com.avramenko.tableapp.domain.TableRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Zero-based. */
data class CellPosition(val row: Int, val column: Int)

/** The open edit dialog: [text] is what the user typed, the cell itself changes only after the server confirms. */
data class CellEdit(
    val position: CellPosition,
    val text: String,
    val isSaving: Boolean = false,
    /** The last save failed; the dialog stays open and shows it. */
    val error: TableError? = null,
)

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
    /** Set while the edit dialog is open. */
    val editing: CellEdit? = null,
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

    fun onCellDoubleClick(position: CellPosition) {
        val value = _uiState.value.rows.getOrNull(position.row)?.getOrNull(position.column) ?: return
        _uiState.update { it.copy(editing = CellEdit(position, value)) }
    }

    fun onEditTextChange(text: String) {
        _uiState.update { state ->
            val edit = state.editing
            if (edit == null || edit.isSaving) {
                state
            } else {
                state.copy(editing = edit.copy(text = text.take(TableLimits.MAX_CELL_LENGTH)))
            }
        }
    }

    /** Saves the edit on the server; the cell changes only if that succeeds. Ignored while a save is running. */
    fun onEditConfirm() {
        val state = _uiState.value
        val edit = state.editing
        if (edit == null || edit.isSaving) return

        _uiState.update { it.copy(editing = edit.copy(isSaving = true, error = null)) }
        viewModelScope.launch {
            try {
                repository.updateCell(state.table.id, edit.position.row, edit.position.column, edit.text)
                _uiState.update { it.copy(rows = it.rows.withCell(edit.position, edit.text), editing = null) }
            } catch (e: TableError.NotFound) {
                _uiState.update { it.copy(editing = null, tableLost = true) }
            } catch (e: TableError) {
                _uiState.update { it.copy(editing = it.editing?.copy(isSaving = false, error = e)) }
            }
        }
    }

    /** Closes the dialog without saving; not while a save is running, because its result is still to come. */
    fun onEditDismiss() {
        _uiState.update { if (it.editing?.isSaving == true) it else it.copy(editing = null) }
    }
}

/** Copies only the changed row; the other rows stay the same instances, so their composables are skipped. */
private fun List<List<String>>.withCell(position: CellPosition, value: String): List<List<String>> {
    val changedRow = this[position.row].toMutableList().also { it[position.column] = value }
    return toMutableList().also { it[position.row] = changedRow }
}
