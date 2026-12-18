package com.avramenko.tableapp.data

import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.domain.TableRepository
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

/** The server's maximum page size. */
private const val PAGE_SIZE = 100

/** The only public entry point of `:data`. [baseUrl] must end with `/`. */
fun createTableRepository(baseUrl: String, logHttp: Boolean): TableRepository {
    val json = Json { ignoreUnknownKeys = true }
    val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .apply {
            if (logHttp) {
                addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BASIC))
            }
        }
        .build()
    val api = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(TableApi::class.java)
    return TableRepositoryImpl(api, json)
}

internal class TableRepositoryImpl(
    private val api: TableApi,
    private val json: Json,
) : TableRepository {

    override suspend fun createTable(rowCount: Int, columnCount: Int): Table = call {
        api.createTable(CreateTableRequest(rowCount = rowCount, columnCount = columnCount)).toTable()
    }

    override suspend fun getLatestTable(): Table? =
        try {
            call { api.getLatestTable().toTable() }
        } catch (e: TableError.NotFound) {
            null // the server has no table: not an error for the caller
        }

    override suspend fun getRows(tableId: String, offset: Int): List<List<String>> = call {
        api.getRows(tableId, offset = offset, limit = PAGE_SIZE).rows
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

    private fun TableDto.toTable() = Table(id = id, rowCount = rowCount, columnCount = columnCount)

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
