package com.avramenko.tableapp.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.avramenko.tableapp.R
import com.avramenko.tableapp.domain.TableError

@StringRes
private fun TableError.messageRes(): Int = when (this) {
    is TableError.Connection -> R.string.error_connection
    is TableError.NotFound -> R.string.error_not_found
    is TableError.Rejected -> R.string.error_rejected
    is TableError.Unexpected -> R.string.error_unexpected
}

/** [TableError.Rejected] shows the server's own message; every other error maps to a string resource. */
@Composable
fun TableError.userMessage(): String =
    (this as? TableError.Rejected)?.message ?: stringResource(messageRes())
