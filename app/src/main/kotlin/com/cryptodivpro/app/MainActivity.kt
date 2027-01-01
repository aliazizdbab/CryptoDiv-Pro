package com.cryptodivpro.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cryptodivpro.app.ui.theme.CryptoDivColors
import com.cryptodivpro.app.ui.theme.CryptoDivProTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CryptoDivProTheme {
                CryptoDivRootScreen()
            }
        }
    }
}

private data class NavTab(
    val labelRes: Int,
    val icon: ImageVector,
)

@Composable
private fun CryptoDivRootScreen() {
    val tabs = listOf(
        NavTab(R.string.nav_scanner, Icons.Filled.Radar),
        NavTab(R.string.nav_chart, Icons.Filled.CandlestickChart),
        NavTab(R.string.nav_backtest, Icons.Filled.History),
        NavTab(R.string.nav_settings, Icons.Filled.Settings),
    )
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        containerColor = CryptoDivColors.Background,
        bottomBar = {
            NavigationBar(containerColor = CryptoDivColors.Surface) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                        label = { Text(stringResource(tab.labelRes)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = CryptoDivColors.Accent,
            )
            Text(
                text = stringResource(tabs[selectedTab].labelRes),
                style = MaterialTheme.typography.titleMedium,
                color = CryptoDivColors.TextPrimary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodySmall,
                color = CryptoDivColors.TextMuted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
