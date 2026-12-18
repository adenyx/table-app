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
import com.avramenko.tableapp.ui.theme.TableAppTheme

private const val MIN_TABLET_SMALLEST_WIDTH_DP = 600

@Composable
fun TableAppRoot() {
    TableAppTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            if (LocalConfiguration.current.smallestScreenWidthDp < MIN_TABLET_SMALLEST_WIDTH_DP) {
                CenteredMessage(stringResource(R.string.tablet_only_message))
            } else {
                // Placeholder until the navigation host is added.
                CenteredMessage(stringResource(R.string.placeholder_message))
            }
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

@Preview(name = "Tablet", device = Devices.PIXEL_TABLET)
@Preview(name = "Phone", device = Devices.PIXEL_7)
@Composable
private fun TableAppRootPreview() {
    TableAppRoot()
}
