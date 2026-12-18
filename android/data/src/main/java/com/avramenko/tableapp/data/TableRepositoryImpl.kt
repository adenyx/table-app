package com.avramenko.tableapp.data

import com.avramenko.tableapp.domain.RowsPage
import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.domain.TableRepository
import com.avramenko.tableapp.domain.TableSize
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/** The server's maximum page size. */
private const val PAGE_SIZE = 100

internal class TableRepositoryImpl(
    private val api: TableApi,
    private val json: Json,
) : TableRepository {

    override suspend fun createTable(size: TableSize): Table = call {
        val table = api.createTable(CreateTableRequest(rowCount = size.rows, columnCount = size.columns))
        Table(id = table.id, size = TableSize(rows = table.rowCount, columns = table.columnCount))
    }

    override suspend fun getRows(tableId: String, offset: Int): RowsPage = call {
        val page = api.getRows(tableId, offset = offset, limit = PAGE_SIZE)
        RowsPage(total = page.total, rows = page.rows)
    }

    override suspend fun updateCell(tableId: String, row: Int, column: Int, value: String) {
        call { api.updateCell(tableId, CellDto(row = row, column = column, value = value)) }
    }

    /** The only place where exceptions become [TableError]. */
    private suspend fun <T> call(block: suspend () -> T): T {
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            throw e.toTableError()
        } catch (e: IOException) {
            throw TableError.Connection(e)
        } catch (e: Exception) { // SerializationException and anything unexpected
            throw TableError.Unexpected(e)
        }
    }

    private fun HttpException.toTableError(): TableError {
        val error = errorOrNull()
        return when {
            code() == 404 && error?.code == "TABLE_NOT_FOUND" -> TableError.NotFound()
            code() in 400..499 && error != null -> TableError.Rejected(error.message)
            else -> TableError.Unexpected(this)
        }
    }

    /** The server's error body, or `null` if there is none or it can't be read. */
    private fun HttpException.errorOrNull(): ErrorDto? {
        val body = try {
            response()?.errorBody()?.string()
        } catch (ignored: IOException) {
            null
        } ?: return null
        return try {
            json.decodeFromString<ErrorResponse>(body).error
        } catch (ignored: SerializationException) {
            null
        }
    }
}
