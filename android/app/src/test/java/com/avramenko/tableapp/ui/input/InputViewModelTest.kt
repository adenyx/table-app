package com.avramenko.tableapp.ui.input

import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.ui.FakeTableRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class InputViewModelTest {
    private val repository = FakeTableRepository()
    private lateinit var viewModel: InputViewModel

    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        viewModel = InputViewModel(repository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun fields_keepOnlyDigits() {
        viewModel.onRowsChange("1a2 b-3.")
        viewModel.onColumnsChange("x4")

        assertEquals("123", state.rowsText)
        assertEquals("4", state.columnsText)
    }

    @Test
    fun fields_acceptAtMostFourCharacters() {
        viewModel.onRowsChange("123456")
        viewModel.onColumnsChange("98765")

        assertEquals("1234", state.rowsText)
        assertEquals("9876", state.columnsText)
    }

    @Test
    fun rows_validateAgainstLimits() {
        viewModel.onColumnsChange("3")

        for ((text, valid) in listOf("0" to false, "1" to true, "1000" to true, "1001" to false)) {
            viewModel.onRowsChange(text)

            assertEquals("rowsError for rows=$text", !valid, state.rowsError)
            assertEquals("canSubmit for rows=$text", valid, state.canSubmit)
            assertFalse("columnsError for rows=$text", state.columnsError)
        }
    }

    @Test
    fun columns_validateAgainstLimits() {
        viewModel.onRowsChange("10")

        for ((text, valid) in listOf("0" to false, "1" to true, "6" to true, "7" to false)) {
            viewModel.onColumnsChange(text)

            assertEquals("columnsError for columns=$text", !valid, state.columnsError)
            assertEquals("canSubmit for columns=$text", valid, state.canSubmit)
            assertFalse("rowsError for columns=$text", state.rowsError)
        }
    }

    @Test
    fun emptyFields_showNoErrorButCannotSubmit() {
        assertFalse(state.rowsError)
        assertFalse(state.columnsError)
        assertFalse(state.canSubmit)
    }

    @Test
    fun canSubmit_requiresBothFieldsValid() {
        viewModel.onRowsChange("10")
        assertFalse(state.canSubmit)

        viewModel.onColumnsChange("3")
        assertTrue(state.canSubmit)

        viewModel.onRowsChange("")
        assertFalse(state.canSubmit)
    }

    @Test
    fun submit_withInvalidInput_doesNothing() = runTest {
        viewModel.onRowsChange("1001")
        viewModel.onColumnsChange("3")

        viewModel.onSubmit()
        runCurrent()

        assertEquals(0, repository.createTableCalls)
        assertFalse(state.isLoading)
    }

    @Test
    fun submit_success_exposesTableToOpenUntilNavigated() = runTest {
        repository.tableId = "abc"
        viewModel.onRowsChange("10")
        viewModel.onColumnsChange("3")

        viewModel.onSubmit()
        runCurrent()

        assertEquals(Table(id = "abc", rowCount = 10, columnCount = 3), state.tableToOpen)
        assertFalse(state.isLoading)
        assertNull(state.error)

        viewModel.onNavigated()

        assertNull(state.tableToOpen)
        assertEquals("10", state.rowsText)
        assertEquals("3", state.columnsText)
    }

    @Test
    fun submit_failure_showsErrorAndStopsLoading() = runTest {
        val error = TableError.Connection(IOException("down"))
        repository.createTableError = error
        viewModel.onRowsChange("10")
        viewModel.onColumnsChange("3")

        viewModel.onSubmit()
        runCurrent()

        assertSame(error, state.error)
        assertFalse(state.isLoading)
        assertNull(state.tableToOpen)
    }

    @Test
    fun changingEitherField_clearsError() = runTest {
        repository.createTableError = TableError.Unexpected()
        viewModel.onRowsChange("10")
        viewModel.onColumnsChange("3")
        viewModel.onSubmit()
        runCurrent()
        assertTrue(state.error != null)

        viewModel.onRowsChange("11")
        assertNull(state.error)

        viewModel.onSubmit()
        runCurrent()
        assertTrue(state.error != null)

        viewModel.onColumnsChange("4")
        assertNull(state.error)
    }

    @Test
    fun submit_whileLoading_callsRepositoryOnce() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.createTableGate = gate
        viewModel.onRowsChange("10")
        viewModel.onColumnsChange("3")

        viewModel.onSubmit()
        viewModel.onSubmit()
        runCurrent()

        assertTrue(state.isLoading)
        assertEquals(1, repository.createTableCalls)

        gate.complete(Unit)
        runCurrent()

        assertFalse(state.isLoading)
        assertEquals(Table(id = "table-1", rowCount = 10, columnCount = 3), state.tableToOpen)
        assertEquals(1, repository.createTableCalls)
    }

    @Test
    fun lastTable_isHiddenWhenServerHasNone() = runTest {
        runCurrent()

        assertFalse(state.hasLastTable)
    }

    @Test
    fun lastTable_isShownWhenServerHasOne() = runTest {
        repository.latestTable = Table(id = "last", rowCount = 4, columnCount = 2)
        viewModel = InputViewModel(repository)
        runCurrent()

        assertTrue(state.hasLastTable)
        assertNull(state.tableToOpen)
    }

    @Test
    fun lastTable_checkFailure_keepsItHiddenWithoutError() = runTest {
        repository.getLatestTableError = TableError.Connection(IOException("down"))
        viewModel = InputViewModel(repository)
        runCurrent()

        assertFalse(state.hasLastTable)
        assertNull(state.error)
    }

    @Test
    fun lastTable_appearsAfterATableIsBuilt() = runTest {
        runCurrent()
        assertFalse(state.hasLastTable)
        viewModel.onRowsChange("10")
        viewModel.onColumnsChange("3")

        viewModel.onSubmit()
        runCurrent()

        assertTrue(state.hasLastTable)
    }

    @Test
    fun openLastTable_exposesTheServersTableUntilNavigated() = runTest {
        val last = Table(id = "last", rowCount = 4, columnCount = 2)
        repository.latestTable = last
        viewModel = InputViewModel(repository)
        runCurrent()
        viewModel.onRowsChange("10")

        viewModel.onOpenLastTable()
        runCurrent()

        assertEquals(last, state.tableToOpen)
        assertFalse(state.isLoadingLast)
        assertNull(state.error)

        viewModel.onNavigated()

        assertNull(state.tableToOpen)
        assertTrue(state.hasLastTable)
        assertEquals("10", state.rowsText)
        assertEquals(0, repository.createTableCalls)
    }

    @Test
    fun openLastTable_whenServerLostItsTable_hidesTheButton() = runTest {
        repository.latestTable = Table(id = "last", rowCount = 4, columnCount = 2)
        viewModel = InputViewModel(repository)
        runCurrent()
        repository.latestTable = null

        viewModel.onOpenLastTable()
        runCurrent()

        assertFalse(state.hasLastTable)
        assertNull(state.tableToOpen)
        assertNull(state.error)
        assertFalse(state.isLoadingLast)
    }

    @Test
    fun openLastTable_failure_showsErrorAndKeepsTheButton() = runTest {
        repository.latestTable = Table(id = "last", rowCount = 4, columnCount = 2)
        viewModel = InputViewModel(repository)
        runCurrent()
        val error = TableError.Connection(IOException("down"))
        repository.getLatestTableError = error

        viewModel.onOpenLastTable()
        runCurrent()

        assertSame(error, state.error)
        assertTrue(state.hasLastTable)
        assertNull(state.tableToOpen)
        assertFalse(state.isLoadingLast)
    }

    @Test
    fun openLastTable_whileLoading_callsRepositoryOnceAndBlocksSubmit() = runTest {
        repository.latestTable = Table(id = "last", rowCount = 4, columnCount = 2)
        viewModel = InputViewModel(repository)
        runCurrent()
        val callsAfterStart = repository.getLatestTableCalls
        val gate = CompletableDeferred<Unit>()
        repository.getLatestTableGate = gate
        viewModel.onRowsChange("10")
        viewModel.onColumnsChange("3")

        viewModel.onOpenLastTable()
        viewModel.onOpenLastTable()
        viewModel.onSubmit()
        runCurrent()

        assertTrue(state.isLoadingLast)
        assertTrue(state.isBusy)
        assertEquals(1, repository.getLatestTableCalls - callsAfterStart)
        assertEquals(0, repository.createTableCalls)

        gate.complete(Unit)
        runCurrent()

        assertFalse(state.isLoadingLast)
        assertEquals("last", state.tableToOpen?.id)
    }

    @Test
    fun openLastTable_whileBuilding_isIgnored() = runTest {
        repository.latestTable = Table(id = "last", rowCount = 4, columnCount = 2)
        viewModel = InputViewModel(repository)
        runCurrent()
        val callsAfterStart = repository.getLatestTableCalls
        val gate = CompletableDeferred<Unit>()
        repository.createTableGate = gate
        viewModel.onRowsChange("10")
        viewModel.onColumnsChange("3")
        viewModel.onSubmit()
        runCurrent()

        viewModel.onOpenLastTable()
        runCurrent()

        assertTrue(state.isLoading)
        assertFalse(state.isLoadingLast)
        assertEquals(0, repository.getLatestTableCalls - callsAfterStart)
    }
}
