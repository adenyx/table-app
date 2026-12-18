package com.avramenko.tableapp.ui.input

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

/** The longest valid input is the row limit (1000). */
private val MAX_INPUT_LENGTH = TableLimits.ROWS.last.toString().length

data class InputUiState(
    val rowsText: String = "",
    val columnsText: String = "",
    /** `createTable` is in flight. */
    val isLoading: Boolean = false,
    /** The server holds a table, so the "Get last table" button is shown. */
    val hasLastTable: Boolean = false,
    /** `getLatestTable` is in flight after a click on that button. */
    val isLoadingLast: Boolean = false,
    val error: TableError? = null,
    /** Set once there is a table to show (just built, or the last one); the screen navigates and calls `onNavigated()`. */
    val tableToOpen: Table? = null,
) {
    val isBusy: Boolean get() = isLoading || isLoadingLast

    /** A field is flagged only once it is non-empty, so a fresh screen shows no errors. */
    val rowsError: Boolean get() = rowsText.isNotEmpty() && !rowsText.isIn(TableLimits.ROWS)
    val columnsError: Boolean get() = columnsText.isNotEmpty() && !columnsText.isIn(TableLimits.COLUMNS)
    val canSubmit: Boolean get() = rowsText.isIn(TableLimits.ROWS) && columnsText.isIn(TableLimits.COLUMNS)
}

private fun String.isIn(range: IntRange): Boolean = toIntOrNull()?.let { it in range } == true

class InputViewModel(private val repository: TableRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(InputUiState())
    val uiState: StateFlow<InputUiState> = _uiState.asStateFlow()

    init {
        // Only decides whether the "Get last table" button is shown: if the server can't be asked, it stays hidden.
        viewModelScope.launch {
            try {
                if (repository.getLatestTable() != null) {
                    _uiState.update { it.copy(hasLastTable = true) }
                }
            } catch (ignored: TableError) {
            }
        }
    }

    fun onRowsChange(text: String) {
        _uiState.update { it.copy(rowsText = text.digitsOnly(), error = null) }
    }

    fun onColumnsChange(text: String) {
        _uiState.update { it.copy(columnsText = text.digitsOnly(), error = null) }
    }

    fun onSubmit() {
        val state = _uiState.value
        if (!state.canSubmit || state.isBusy) return
        val rowCount = state.rowsText.toInt()
        val columnCount = state.columnsText.toInt()

        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val table = repository.createTable(rowCount, columnCount)
                _uiState.update { it.copy(isLoading = false, hasLastTable = true, tableToOpen = table) }
            } catch (e: TableError) {
                _uiState.update { it.copy(isLoading = false, error = e) }
            }
        }
    }

    /** Asks the server again instead of trusting an earlier answer: another client may have replaced the table. */
    fun onOpenLastTable() {
        if (_uiState.value.isBusy) return

        _uiState.update { it.copy(isLoadingLast = true, error = null) }
        viewModelScope.launch {
            try {
                val table = repository.getLatestTable()
                // `null`: the server has lost its table (a restart), so there is nothing to open any more.
                _uiState.update { it.copy(isLoadingLast = false, hasLastTable = table != null, tableToOpen = table) }
            } catch (e: TableError) {
                _uiState.update { it.copy(isLoadingLast = false, error = e) }
            }
        }
    }

    fun onNavigated() {
        _uiState.update { it.copy(tableToOpen = null) }
    }

    private fun String.digitsOnly(): String = filter { it in '0'..'9' }.take(MAX_INPUT_LENGTH)
}
