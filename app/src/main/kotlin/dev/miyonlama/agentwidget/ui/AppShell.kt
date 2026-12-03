package dev.miyonlama.agentwidget.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(
    destination: AppDestination,
    title: String,
    expanded: Boolean,
    onDestination: (AppDestination) -> Unit,
    content: @Composable () -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(title) }) },
        bottomBar = {
            if (!expanded) {
                NavigationBar {
                    AppDestination.entries.forEach { item ->
                        NavigationBarItem(
                            selected = item == destination,
                            onClick = { onDestination(item) },
                            icon = { DestinationIcon(item) },
                            label = { Text(destinationLabel(item)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Row(Modifier.padding(padding)) {
            if (expanded) {
                NavigationRail(modifier = Modifier.fillMaxHeight()) {
                    AppDestination.entries.forEach { item ->
                        NavigationRailItem(
                            selected = item == destination,
                            onClick = { onDestination(item) },
                            icon = { DestinationIcon(item) },
                            label = { Text(destinationLabel(item)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
            Box(Modifier.weight(1f)) { content() }
        }
    }
}

@Composable
private fun DestinationIcon(destination: AppDestination) {
    val resource = when (destination) {
        AppDestination.Browse -> android.R.drawable.ic_menu_view
        AppDestination.MyWidgets -> android.R.drawable.ic_menu_agenda
        AppDestination.Settings -> android.R.drawable.ic_menu_manage
    }
    Icon(painter = painterResource(resource), contentDescription = destinationLabel(destination))
}
