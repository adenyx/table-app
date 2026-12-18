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

    override suspend fun updateCell(tableId: String, row: Int, column: Int, value: String): Unit =
        TODO("Not used by the input and table screens")
}
