package com.avramenko.tableapp.domain

/** Methods throw only [TableError]. */
interface TableRepository {
    suspend fun createTable(size: TableSize): Table

    /** The page size (100, the server maximum) is a `:data` detail. */
    suspend fun getRows(tableId: String, offset: Int): RowsPage

    suspend fun updateCell(tableId: String, row: Int, column: Int, value: String)
}
