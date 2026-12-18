package com.avramenko.tableapp.data

import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableError
import com.avramenko.tableapp.domain.TableRepository
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Runs the real [createTableRepository] against a [MockWebServer]. */
class TableRepositoryImplTest {
    private val server = MockWebServer()
    private lateinit var repository: TableRepository

    @Before
    fun setUp() {
        server.start()
        repository = createTableRepository(server.url("/").toString(), logHttp = false)
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun createTable_sendsSizeAndMapsResponse() = runTest {
        enqueueJson(201, """{"id":"abc","rowCount":3,"columnCount":2}""")

        val table = repository.createTable(rowCount = 3, columnCount = 2)

        assertEquals(Table(id = "abc", rowCount = 3, columnCount = 2), table)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/tables", request.url.encodedPath)
        assertEquals("""{"rowCount":3,"columnCount":2}""", request.body?.utf8())
    }

    @Test
    fun getLatestTable_mapsResponse() = runTest {
        enqueueJson(200, """{"id":"abc","rowCount":3,"columnCount":2}""")

        val table = repository.getLatestTable()

        assertEquals(Table(id = "abc", rowCount = 3, columnCount = 2), table)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/tables/latest", request.url.encodedPath)
    }

    @Test
    fun getLatestTable_whenServerHasNone_isNull() = runTest {
        enqueueJson(404, """{"error":{"code":"TABLE_NOT_FOUND","message":"No table has been created yet"}}""")

        assertNull(repository.getLatestTable())
    }

    @Test
    fun getLatestTable_serverError_isStillAnError() = runTest {
        enqueueJson(500, """{"error":{"code":"INTERNAL_ERROR","message":"Internal server error"}}""")

        expectError<TableError.Unexpected> { repository.getLatestTable() }
    }

    @Test
    fun getRows_requestsOffsetWithMaxPageSizeAndMapsResponse() = runTest {
        enqueueJson(200, """{"offset":200,"limit":100,"total":250,"rows":[["ekuL","IxB"],["tyj","XbQY"]]}""")

        val rows = repository.getRows("abc", offset = 200)

        assertEquals(listOf(listOf("ekuL", "IxB"), listOf("tyj", "XbQY")), rows)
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

        val error = expectError<TableError.Rejected> { repository.createTable(rowCount = 5000, columnCount = 2) }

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

        expectError<TableError.Connection> { repository.createTable(rowCount = 1, columnCount = 1) }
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
