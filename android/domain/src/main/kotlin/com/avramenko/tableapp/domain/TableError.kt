package com.avramenko.tableapp.domain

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
