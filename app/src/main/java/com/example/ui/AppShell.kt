package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.Api
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.contract.ContractConsoleScreen
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.trading.TradingDashboardScreen
import com.example.ui.trading.TradingViewModel

enum class AppDestination {
  TRADE,
  ORDERS,
  CONTRACT,
}

@Composable
fun Mt5AppShell(
  tradingViewModel: TradingViewModel = viewModel(),
) {
  var currentDestination by rememberSaveable { mutableStateOf(AppDestination.TRADE) }
  val tradingState by tradingViewModel.uiState.collectAsStateWithLifecycle()

  BoxWithConstraints(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(colors = listOf(ObsidianBg, Color(0xFF0E1522), ObsidianBg))
        )
  ) {
    val isExpanded = maxWidth >= 600.dp

    if (isExpanded) {
      Row(modifier = Modifier.fillMaxSize()) {
        NavigationRail(
          containerColor = ObsidianSurface,
          contentColor = TextPrimary,
          modifier = Modifier.fillMaxHeight(),
        ) {
          Spacer(modifier = Modifier.height(16.dp))
          AppDestination.entries.forEach { dest ->
            val selected = currentDestination == dest
            NavigationRailItem(
              selected = selected,
              onClick = { currentDestination = dest },
              icon = { DestinationIcon(dest = dest, selected = selected) },
              label = { Text(destinationLabel(dest), maxLines = 1) },
              colors =
                NavigationRailItemDefaults.colors(
                  selectedIconColor = EmeraldPrimary,
                  selectedTextColor = EmeraldPrimary,
                  indicatorColor = EmeraldContainer,
                  unselectedIconColor = TextSecondary,
                  unselectedTextColor = TextSecondary,
                ),
              modifier = Modifier.testTag("nav_${dest.name.lowercase()}"),
            )
          }
        }
        Scaffold(
          containerColor = Color.Transparent,
          contentWindowInsets = WindowInsets.safeDrawing,
        ) { innerPadding ->
          DestinationContent(
            destination = currentDestination,
            tradingState = tradingState,
            tradingViewModel = tradingViewModel,
            modifier = Modifier.padding(innerPadding),
          )
        }
      }
    } else {
      Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
          NavigationBar(
            containerColor = ObsidianSurface,
            tonalElevation = 4.dp,
            modifier = Modifier.navigationBarsPadding(),
          ) {
            AppDestination.entries.forEach { dest ->
              val selected = currentDestination == dest
              NavigationBarItem(
                selected = selected,
                onClick = { currentDestination = dest },
                icon = { DestinationIcon(dest = dest, selected = selected) },
                label = { Text(destinationLabel(dest), maxLines = 1) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = EmeraldPrimary,
                    selectedTextColor = EmeraldPrimary,
                    indicatorColor = EmeraldContainer,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary,
                  ),
                modifier = Modifier.testTag("nav_${dest.name.lowercase()}"),
              )
            }
          }
        },
      ) { innerPadding ->
        DestinationContent(
          destination = currentDestination,
          tradingState = tradingState,
          tradingViewModel = tradingViewModel,
          modifier = Modifier.padding(innerPadding),
        )
      }
    }
  }
}

@Composable
private fun DestinationContent(
  destination: AppDestination,
  tradingState: com.example.ui.trading.TradingUiState,
  tradingViewModel: TradingViewModel,
  modifier: Modifier = Modifier,
) {
  when (destination) {
    AppDestination.TRADE ->
      TradingDashboardScreen(
        uiState = tradingState,
        viewModel = tradingViewModel,
        ordersOnlyMode = false,
        modifier = modifier,
      )
    AppDestination.ORDERS ->
      TradingDashboardScreen(
        uiState = tradingState,
        viewModel = tradingViewModel,
        ordersOnlyMode = true,
        modifier = modifier,
      )
    AppDestination.CONTRACT ->
      ContractConsoleScreen(modifier = modifier)
  }
}

@Composable
private fun DestinationIcon(dest: AppDestination, selected: Boolean) {
  val icon =
    when (dest) {
      AppDestination.TRADE ->
        if (selected) Icons.Filled.CandlestickChart else Icons.Outlined.CandlestickChart
      AppDestination.ORDERS ->
        if (selected) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong
      AppDestination.CONTRACT ->
        if (selected) Icons.Filled.Api else Icons.Outlined.Api
    }
  Icon(imageVector = icon, contentDescription = destinationLabel(dest))
}

@Composable
private fun destinationLabel(dest: AppDestination): String =
  when (dest) {
    AppDestination.TRADE -> stringResource(R.string.tab_trade)
    AppDestination.ORDERS -> stringResource(R.string.tab_orders)
    AppDestination.CONTRACT -> stringResource(R.string.tab_contract)
  }
