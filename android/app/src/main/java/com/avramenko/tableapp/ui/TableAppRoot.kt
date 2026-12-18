package com.avramenko.tableapp.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.avramenko.tableapp.R
import com.avramenko.tableapp.domain.Table
import com.avramenko.tableapp.domain.TableRepository
import com.avramenko.tableapp.ui.input.InputScreen
import com.avramenko.tableapp.ui.input.InputViewModel
import com.avramenko.tableapp.ui.table.TableScreen
import com.avramenko.tableapp.ui.table.TableViewModel
import kotlinx.serialization.Serializable

private const val MIN_TABLET_SMALLEST_WIDTH_DP = 600

@Serializable
data object InputRoute

@Serializable
data class TableRoute(val tableId: String, val rowCount: Int, val columnCount: Int)

@Composable
fun TableAppRoot(repository: TableRepository) {
    TableAppTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            if (LocalConfiguration.current.smallestScreenWidthDp < MIN_TABLET_SMALLEST_WIDTH_DP) {
                CenteredMessage(stringResource(R.string.tablet_only_message))
            } else {
                TableAppNavHost(repository)
            }
        }
    }
}

@Composable
private fun TableAppNavHost(repository: TableRepository) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = InputRoute) {
        composable<InputRoute> {
            InputScreen(
                viewModel = viewModel { InputViewModel(repository) },
                onTableCreated = { table ->
                    navController.navigate(TableRoute(table.id, table.rowCount, table.columnCount))
                },
            )
        }
        composable<TableRoute> { entry ->
            val route = entry.toRoute<TableRoute>()
            TableScreen(
                viewModel = viewModel {
                    TableViewModel(Table(route.tableId, route.rowCount, route.columnCount), repository)
                },
                // Pops down to the input screen but never past it, so a repeated call (a double tap on OK) is harmless.
                onBack = { navController.popBackStack(InputRoute, inclusive = false) },
            )
        }
    }
}

@Composable
private fun CenteredMessage(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/** What a phone shows; the tablet content is previewed by the screens themselves. */
@Preview(name = "Phone", device = Devices.PIXEL_7)
@Composable
private fun TabletOnlyPreview() {
    TableAppTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            CenteredMessage(stringResource(R.string.tablet_only_message))
        }
    }
}
