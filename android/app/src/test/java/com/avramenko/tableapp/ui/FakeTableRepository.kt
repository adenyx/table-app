package com.avramenko.tableapp.ui

import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.domain.TableRepository
import kotlinx.coroutines.CompletableDeferred

/** In-memory [TableRepository] for ViewModel tests. */
class FakeTableRepository : TableRepository {
    /** Id of the table returned by [createTable]. */
    var tableId: String = "table-1"

    /** When set, [createTable] throws it instead of returning a table. */
    var createTableError: TableError? = null

    /** When set, [createTable] suspends until it is completed, so a test can observe the loading state. */
    var createTableGate: CompletableDeferred<Unit>? = null

    var createTableCalls: Int = 0
        private set

    /** The returned [Table] echoes the requested size, so tests check what was sent through it. */
    override suspend fun createTable(rowCount: Int, columnCount: Int): Table {
        createTableCalls++
        createTableGate?.await()
        createTableError?.let { throw it }
        return Table(id = tableId, rowCount = rowCount, columnCount = columnCount)
    }

    /** The table [getLatestTable] returns; `null` means the server has none. */
    var latestTable: Table? = null

    /** When set, [getLatestTable] throws it instead of returning [latestTable]. */
    var getLatestTableError: TableError? = null

    /** When set, [getLatestTable] suspends until it is completed, so a test can observe the loading state. */
    var getLatestTableGate: CompletableDeferred<Unit>? = null

    var getLatestTableCalls: Int = 0
        private set

    override suspend fun getLatestTable(): Table? {
        getLatestTableCalls++
        getLatestTableGate?.await()
        getLatestTableError?.let { throw it }
        return latestTable
    }

    /** All the rows of the table; [getRows] serves them in pages. */
    var rows: List<List<String>> = emptyList()

    /** Rows per page; the real server's maximum is 100. */
    var pageSize: Int = 100

    /** When set, [getRows] throws it instead of returning a page. */
    var getRowsError: TableError? = null

    /** When set, [getRows] suspends until it is completed, so a test can observe the loading state. */
    var getRowsGate: CompletableDeferred<Unit>? = null

    /** The `offset` of every [getRows] call, in order. */
    val getRowsOffsets = mutableListOf<Int>()

    override suspend fun getRows(tableId: String, offset: Int): List<List<String>> {
        getRowsOffsets += offset
        getRowsGate?.await()
        getRowsError?.let { throw it }
        return rows.drop(offset).take(pageSize)
    }

    /** When set, [updateCell] throws it instead of saving. */
    var updateCellError: TableError? = null

    /** When set, [updateCell] suspends until it is completed, so a test can observe the saving state. */
    var updateCellGate: CompletableDeferred<Unit>? = null

    /** Every [updateCell] call, in order. */
    val updateCellCalls = mutableListOf<CellUpdate>()

    data class CellUpdate(val tableId: String, val row: Int, val column: Int, val value: String)

    override suspend fun updateCell(tableId: String, row: Int, column: Int, value: String) {
        updateCellCalls += CellUpdate(tableId, row, column, value)
        updateCellGate?.await()
        updateCellError?.let { throw it }
    }
}
