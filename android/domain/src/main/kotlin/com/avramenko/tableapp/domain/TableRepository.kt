package com.avramenko.tableapp.domain

/** Methods throw only [TableError]. */
interface TableRepository {
    suspend fun createTable(rowCount: Int, columnCount: Int): Table

    /** The table the server holds now, or `null` if it has none (nothing created yet, or the server restarted). */
    suspend fun getLatestTable(): Table?

    /** Up to 100 rows (the server maximum, a `:data` detail); fewer or none past the end of the table. */
    suspend fun getRows(tableId: String, offset: Int): List<List<String>>

    suspend fun updateCell(tableId: String, row: Int, column: Int, value: String)
}

sealed class TableError(message: String? = null, cause: Throwable? = null) : Exception(message, cause) {
    /** Server down, unreachable or timed out (an `IOException`). */
    class Connection(cause: Throwable) : TableError(cause = cause)

    /** `404 TABLE_NOT_FOUND`: the table was replaced by a newer `POST`. */
    class NotFound : TableError()

    /** Any other 4xx, with the server's message. */
    class Rejected(message: String) : TableError(message)

    /** 5xx, an unparsable response, anything else. */
    class Unexpected(cause: Throwable? = null) : TableError(cause = cause)
}
