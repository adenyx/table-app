package com.avramenko.tableapp.ui

import com.avramenko.tableapp.domain.RowsPage
import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.domain.TableRepository
import com.avramenko.tableapp.domain.TableSize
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

    var lastCreatedSize: TableSize? = null
        private set

    override suspend fun createTable(size: TableSize): Table {
        createTableCalls++
        lastCreatedSize = size
        createTableGate?.await()
        createTableError?.let { throw it }
        return Table(id = tableId, size = size)
    }

    override suspend fun getRows(tableId: String, offset: Int): RowsPage =
        TODO("Not used by the input screen")

    override suspend fun updateCell(tableId: String, row: Int, column: Int, value: String): Unit =
        TODO("Not used by the input screen")
}
