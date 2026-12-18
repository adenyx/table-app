package com.avramenko.tableapp.ui.table

import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.ui.FakeTableRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class TableViewModelTest {
    private val repository = FakeTableRepository()
    private val allRows = List(5) { row -> List(2) { column -> "r$row-c$column" } }
    private lateinit var viewModel: TableViewModel

    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        repository.rows = allRows
        repository.pageSize = 2
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Called by each test after it has set up the [repository], because the ViewModel starts loading in `init`. */
    private fun createViewModel(rowCount: Int = allRows.size) {
        viewModel = TableViewModel(Table(id = "table-1", rowCount = rowCount, columnCount = 2), repository)
    }

    @Test
    fun init_loadsFirstPage() = runTest {
        createViewModel()

        assertTrue(state.isLoading)
        assertTrue(state.rows.isEmpty())

        runCurrent()

        assertFalse(state.isLoading)
        assertEquals(allRows.take(2), state.rows)
        assertEquals(listOf(0), repository.getRowsOffsets)
        assertNull(state.error)
        assertFalse(state.tableLost)
    }

    @Test
    fun loadMore_appendsPagesAndStopsAtRowCount() = runTest {
        createViewModel()
        runCurrent()

        viewModel.loadMore()
        runCurrent()
        assertEquals(allRows.take(4), state.rows)

        viewModel.loadMore()
        runCurrent()
        assertEquals(allRows, state.rows)

        viewModel.loadMore()
        runCurrent()
        assertEquals(allRows, state.rows)
        assertEquals(listOf(0, 2, 4), repository.getRowsOffsets)
    }

    @Test
    fun loadMore_stopsAfterEmptyPage() = runTest {
        // The table claims 10 rows, but the server only has 5.
        createViewModel(rowCount = 10)
        runCurrent()
        repeat(3) {
            viewModel.loadMore()
            runCurrent()
        }

        assertEquals(allRows, state.rows)
        assertEquals(listOf(0, 2, 4, 5), repository.getRowsOffsets)

        viewModel.loadMore()
        runCurrent()

        assertEquals(listOf(0, 2, 4, 5), repository.getRowsOffsets)
        assertFalse(state.isLoading)
    }

    @Test
    fun loadMore_whileLoading_sendsOneRequest() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.getRowsGate = gate
        createViewModel()

        viewModel.loadMore()
        viewModel.loadMore()
        runCurrent()

        assertTrue(state.isLoading)
        assertEquals(listOf(0), repository.getRowsOffsets)

        gate.complete(Unit)
        runCurrent()

        assertFalse(state.isLoading)
        assertEquals(allRows.take(2), state.rows)
        assertEquals(listOf(0), repository.getRowsOffsets)
    }

    @Test
    fun firstPageError_showsErrorUntilRetry() = runTest {
        val error = TableError.Connection(IOException("down"))
        repository.getRowsError = error
        createViewModel()
        runCurrent()

        assertSame(error, state.error)
        assertFalse(state.isLoading)
        assertTrue(state.rows.isEmpty())

        viewModel.loadMore()
        runCurrent()
        assertEquals(1, repository.getRowsOffsets.size)

        repository.getRowsError = null
        viewModel.retry()
        assertNull(state.error)
        runCurrent()

        assertEquals(allRows.take(2), state.rows)
        assertNull(state.error)
        assertEquals(listOf(0, 0), repository.getRowsOffsets)
    }

    @Test
    fun laterPageError_keepsLoadedRowsAndRetryContinuesFromThem() = runTest {
        createViewModel()
        runCurrent()
        repository.getRowsError = TableError.Unexpected()

        viewModel.loadMore()
        runCurrent()

        assertTrue(state.error is TableError.Unexpected)
        assertEquals(allRows.take(2), state.rows)

        repository.getRowsError = null
        viewModel.retry()
        runCurrent()

        assertNull(state.error)
        assertEquals(allRows.take(4), state.rows)
        assertEquals(listOf(0, 2, 2), repository.getRowsOffsets)
    }

    @Test
    fun cellClick_togglesSelection() = runTest {
        createViewModel()
        runCurrent()
        val a = CellPosition(row = 0, column = 1)
        val b = CellPosition(row = 1, column = 0)

        viewModel.onCellClick(a)
        viewModel.onCellClick(b)
        assertEquals(setOf(a, b), state.selected)

        viewModel.onCellClick(a)
        assertEquals(setOf(b), state.selected)

        viewModel.onCellClick(b)
        assertTrue(state.selected.isEmpty())
    }

    @Test
    fun notFound_setsTableLostInsteadOfError() = runTest {
        createViewModel()
        runCurrent()
        repository.getRowsError = TableError.NotFound()

        viewModel.loadMore()
        runCurrent()

        assertTrue(state.tableLost)
        assertNull(state.error)
        assertFalse(state.isLoading)
        assertEquals(allRows.take(2), state.rows)

        viewModel.loadMore()
        runCurrent()

        assertEquals(listOf(0, 2), repository.getRowsOffsets)
    }
}
