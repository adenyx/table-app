package com.avramenko.tableapp.data

import com.avramenko.tableapp.domain.RowsPage
import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.domain.TableRepository
import com.avramenko.tableapp.domain.TableSize
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication

/** Runs the real [dataModule] against a [MockWebServer]. */
class TableRepositoryImplTest {
    private val server = MockWebServer()
    private lateinit var koin: KoinApplication
    private lateinit var repository: TableRepository

    @Before
    fun setUp() {
        server.start()
        koin = koinApplication { modules(dataModule(server.url("/").toString(), logHttp = false)) }
        repository = koin.koin.get()
    }

    @After
    fun tearDown() {
        koin.close()
        server.close()
    }

    @Test
    fun createTable_sendsSizeAndMapsResponse() = runTest {
        enqueueJson(201, """{"id":"abc","rowCount":3,"columnCount":2}""")

        val table = repository.createTable(TableSize(rows = 3, columns = 2))

        assertEquals(Table(id = "abc", size = TableSize(rows = 3, columns = 2)), table)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/tables", request.url.encodedPath)
        assertEquals("""{"rowCount":3,"columnCount":2}""", request.body?.utf8())
    }

    @Test
    fun getRows_requestsOffsetWithMaxPageSizeAndMapsResponse() = runTest {
        enqueueJson(200, """{"offset":200,"limit":100,"total":250,"rows":[["ekuL","IxB"],["tyj","XbQY"]]}""")

        val page = repository.getRows("abc", offset = 200)

        assertEquals(RowsPage(total = 250, rows = listOf(listOf("ekuL", "IxB"), listOf("tyj", "XbQY"))), page)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/tables/abc/rows", request.url.encodedPath)
        assertEquals("200", request.url.queryParameter("offset"))
        assertEquals("100", request.url.queryParameter("limit"))
    }

    @Test
    fun updateCell_patchesCellWithValue() = runTest {
        enqueueJson(200, """{"row":1,"column":0,"value":"Hi"}""")

        repository.updateCell("abc", row = 1, column = 0, value = "Hi")

        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/api/tables/abc/cells", request.url.encodedPath)
        assertEquals("""{"row":1,"column":0,"value":"Hi"}""", request.body?.utf8())
    }

    @Test
    fun tableNotFound_isNotFound() = runTest {
        enqueueJson(404, """{"error":{"code":"TABLE_NOT_FOUND","message":"Table not found"}}""")

        expectError<TableError.NotFound> { repository.getRows("old", offset = 0) }
    }

    @Test
    fun validationError_isRejectedWithServerMessage() = runTest {
        enqueueJson(400, """{"error":{"code":"VALIDATION_ERROR","message":"rowCount: must be at most 1000"}}""")

        val error = expectError<TableError.Rejected> { repository.createTable(TableSize(rows = 5000, columns = 2)) }

        assertEquals("rowCount: must be at most 1000", error.message)
    }

    @Test
    fun serverError_isUnexpected() = runTest {
        enqueueJson(500, """{"error":{"code":"INTERNAL_ERROR","message":"Internal server error"}}""")

        expectError<TableError.Unexpected> { repository.getRows("abc", offset = 0) }
    }

    @Test
    fun unreadableResponse_isUnexpected() = runTest {
        enqueueJson(200, "<html>not json</html>")

        expectError<TableError.Unexpected> { repository.getRows("abc", offset = 0) }
    }

    @Test
    fun unreachableServer_isConnection() = runTest {
        server.close()

        expectError<TableError.Connection> { repository.createTable(TableSize(rows = 1, columns = 1)) }
    }

    private fun enqueueJson(code: Int, body: String) {
        server.enqueue(
            MockResponse.Builder()
                .code(code)
                .addHeader("Content-Type", "application/json")
                .body(body)
                .build(),
        )
    }

    private inline fun <reified E : TableError> expectError(block: () -> Unit): E {
        try {
            block()
        } catch (e: TableError) {
            assertTrue("Expected ${E::class.simpleName}, got $e", e is E)
            return e as E
        }
        throw AssertionError("Expected ${E::class.simpleName}, but nothing was thrown")
    }
}
