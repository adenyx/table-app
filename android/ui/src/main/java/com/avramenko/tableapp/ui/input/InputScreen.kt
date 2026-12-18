package com.avramenko.tableapp.ui.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.domain.TableLimits
import com.avramenko.tableapp.ui.R
import com.avramenko.tableapp.ui.theme.TableAppTheme
import com.avramenko.tableapp.ui.userMessage
import org.koin.compose.viewmodel.koinViewModel
import java.io.IOException

/** Gets the [InputViewModel] and calls [onTableCreated] once per created table. */
@Composable
fun InputScreen(
    onTableCreated: (Table) -> Unit,
    viewModel: InputViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.createdTable) {
        state.createdTable?.let { table ->
            onTableCreated(table)
            viewModel.onNavigated()
        }
    }

    InputScreen(
        state = state,
        onRowsChange = viewModel::onRowsChange,
        onColumnsChange = viewModel::onColumnsChange,
        onSubmit = viewModel::onSubmit,
    )
}

@Composable
fun InputScreen(
    state: InputUiState,
    onRowsChange: (String) -> Unit,
    onColumnsChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val submit = {
        focusManager.clearFocus()
        onSubmit()
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(32.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Text(
                        text = stringResource(R.string.input_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SizeField(
                            value = state.rowsText,
                            onValueChange = onRowsChange,
                            label = stringResource(R.string.input_rows_label),
                            range = TableLimits.ROWS,
                            isError = state.rowsError,
                            enabled = !state.isLoading,
                            imeAction = ImeAction.Next,
                            modifier = Modifier.weight(1f),
                        )
                        // Centred on the fields' outline: OutlinedTextField reserves 8dp above its 56dp outline
                        // for the floating label, and the supporting text below must not move the sign.
                        Box(modifier = Modifier.padding(top = 8.dp).height(56.dp), contentAlignment = Alignment.Center) {
                            Text(text = "×", style = MaterialTheme.typography.headlineSmall)
                        }
                        SizeField(
                            value = state.columnsText,
                            onValueChange = onColumnsChange,
                            label = stringResource(R.string.input_columns_label),
                            range = TableLimits.COLUMNS,
                            isError = state.columnsError,
                            enabled = !state.isLoading,
                            imeAction = ImeAction.Done,
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Button(
                        onClick = submit,
                        enabled = state.canSubmit,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(stringResource(R.string.input_submit))
                        }
                    }

                    state.error?.let { error ->
                        Text(
                            text = error.userMessage(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

/** Shows the allowed [range] under the field, or the same range as an error once the value is outside it. */
@Composable
private fun SizeField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    range: IntRange,
    isError: Boolean,
    enabled: Boolean,
    imeAction: ImeAction,
    modifier: Modifier = Modifier,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        label = { Text(label) },
        supportingText = {
            val textRes = if (isError) R.string.input_range_error else R.string.input_range_hint
            Text(stringResource(textRes, range.first, range.last))
        },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        keyboardActions = keyboardActions,
    )
}

@Composable
private fun InputScreenPreview(state: InputUiState) {
    TableAppTheme {
        InputScreen(state = state, onRowsChange = {}, onColumnsChange = {}, onSubmit = {})
    }
}

@Preview(name = "Empty", device = Devices.TABLET)
@Composable
private fun InputScreenEmptyPreview() {
    InputScreenPreview(InputUiState())
}

@Preview(name = "Field errors", device = Devices.TABLET)
@Composable
private fun InputScreenFieldErrorsPreview() {
    InputScreenPreview(InputUiState(rowsText = "1001", columnsText = "7"))
}

@Preview(name = "Loading", device = Devices.TABLET)
@Composable
private fun InputScreenLoadingPreview() {
    InputScreenPreview(InputUiState(rowsText = "10", columnsText = "3", isLoading = true))
}

@Preview(name = "Server error", device = Devices.TABLET)
@Composable
private fun InputScreenServerErrorPreview() {
    InputScreenPreview(
        InputUiState(
            rowsText = "10",
            columnsText = "3",
            error = TableError.Connection(IOException("Connection refused")),
        ),
    )
}
