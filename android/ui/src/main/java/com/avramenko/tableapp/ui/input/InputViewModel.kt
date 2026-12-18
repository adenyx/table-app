package com.avramenko.tableapp.ui.input

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.domain.TableLimits
import com.avramenko.tableapp.domain.TableRepository
import com.avramenko.tableapp.domain.TableSize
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
    val isLoading: Boolean = false,
    val error: TableError? = null,
    /** Set once the server has built the table; the screen navigates and calls `onNavigated()`. */
    val createdTable: Table? = null,
) {
    /** A field is flagged only once it is non-empty, so a fresh screen shows no errors. */
    val rowsError: Boolean get() = rowsText.isNotEmpty() && !rowsText.isIn(TableLimits.ROWS)
    val columnsError: Boolean get() = columnsText.isNotEmpty() && !columnsText.isIn(TableLimits.COLUMNS)
    val canSubmit: Boolean get() = rowsText.isIn(TableLimits.ROWS) && columnsText.isIn(TableLimits.COLUMNS)
}

private fun String.isIn(range: IntRange): Boolean = toIntOrNull()?.let { it in range } == true

class InputViewModel(private val repository: TableRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(InputUiState())
    val uiState: StateFlow<InputUiState> = _uiState.asStateFlow()

    fun onRowsChange(text: String) {
        _uiState.update { it.copy(rowsText = text.digitsOnly(), error = null) }
    }

    fun onColumnsChange(text: String) {
        _uiState.update { it.copy(columnsText = text.digitsOnly(), error = null) }
    }

    fun onSubmit() {
        val state = _uiState.value
        if (!state.canSubmit || state.isLoading) return
        val size = TableSize(rows = state.rowsText.toInt(), columns = state.columnsText.toInt())

        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val table = repository.createTable(size)
                _uiState.update { it.copy(isLoading = false, createdTable = table) }
            } catch (e: TableError) {
                _uiState.update { it.copy(isLoading = false, error = e) }
            }
        }
    }

    fun onNavigated() {
        _uiState.update { it.copy(createdTable = null) }
    }

    private fun String.digitsOnly(): String = filter { it in '0'..'9' }.take(MAX_INPUT_LENGTH)
}
