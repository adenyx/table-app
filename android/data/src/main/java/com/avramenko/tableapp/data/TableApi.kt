package com.avramenko.tableapp.data

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** The server contract, see `server/README.md`. Non-2xx responses surface as `retrofit2.HttpException`. */
internal interface TableApi {
    @POST("api/tables")
    suspend fun createTable(@Body request: CreateTableRequest): TableDto

    @GET("api/tables/latest")
    suspend fun getLatestTable(): TableDto

    @GET("api/tables/{id}/rows")
    suspend fun getRows(
        @Path("id") tableId: String,
        @Query("offset") offset: Int,
        @Query("limit") limit: Int,
    ): RowsDto

    @PATCH("api/tables/{id}/cells")
    suspend fun updateCell(@Path("id") tableId: String, @Body cell: CellDto): CellDto
}

@Serializable
internal data class CreateTableRequest(val rowCount: Int, val columnCount: Int)

@Serializable
internal data class TableDto(val id: String, val rowCount: Int, val columnCount: Int)

@Serializable
internal data class RowsDto(val rows: List<List<String>>)

/** Request and response body of `PATCH .../cells`. */
@Serializable
internal data class CellDto(val row: Int, val column: Int, val value: String)

/** `{ "error": { "code", "message" } }` */
@Serializable
internal data class ErrorResponse(val error: ErrorDto)

@Serializable
internal data class ErrorDto(val code: String, val message: String)
