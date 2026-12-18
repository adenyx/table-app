package com.avramenko.tableapp.domain

/** Keep in sync with `server/src/config.ts`. */
object TableLimits {
    val ROWS = 1..1000
    val COLUMNS = 1..6
    const val MAX_CELL_LENGTH = 4
}

data class TableSize(val rows: Int, val columns: Int)

data class Table(val id: String, val size: TableSize)

data class RowsPage(val total: Int, val rows: List<List<String>>)
