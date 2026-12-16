package com.example.ui.trading

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.model.OrderSide
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun TradingDashboardScreen(
  uiState: TradingUiState,
  viewModel: TradingViewModel,
  ordersOnlyMode: Boolean = false,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 840.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      val errorMsg = uiState.errorMessage
      if (errorMsg != null) {
        item(key = "error_banner") {
          StatusBanner(
            message = errorMsg,
            isError = true,
            onDismiss = viewModel::clearMessages,
          )
        }
      }

      val statusMsg = uiState.statusMessage
      if (statusMsg != null) {
        item(key = "status_banner") {
          StatusBanner(
            message = statusMsg,
            isError = false,
            onDismiss = viewModel::clearMessages,
          )
        }
      }

      if (!uiState.isAuthenticated) {
        item(key = "login_card") {
          GatewayLoginCard(
            uiState = uiState,
            onBaseUrlChange = viewModel::onBaseUrlChange,
            onAccountIdChange = viewModel::onAccountIdChange,
            onPasswordChange = viewModel::onPasswordChange,
            onServerChange = viewModel::onServerChange,
            onConnectClick = viewModel::connect,
          )
        }
      } else {
        item(key = "account_header") {
          AccountHeaderCard(
            summary = uiState.accountSummary,
            connectionStatus = uiState.connectionStatus,
            reconnectAttempt = uiState.reconnectAttempt,
            telegramStatus = uiState.telegramStatus,
            onOpenTelegramSettings = viewModel::openTelegramSheet,
            onRefresh = viewModel::refreshAccountSummary,
            onDisconnect = viewModel::disconnect,
          )
        }

        if (!ordersOnlyMode) {
          item(key = "market_chart") {
            MarketChartCard(
              symbol = uiState.selectedSymbol,
              chartMode = uiState.chartMode,
              timeframe = uiState.selectedTimeframe,
              candles = uiState.candles,
              activeTick = uiState.marketTicks[uiState.selectedSymbol],
              isLoading = uiState.isLoadingChart,
              inspectedCandleIndex = uiState.inspectedCandleIndex,
              onSelectMode = viewModel::selectChartMode,
              onSelectTimeframe = viewModel::selectTimeframe,
              onInspectCandle = viewModel::setInspectedCandle,
              onRefreshChart = viewModel::refreshChart,
            )
          }

          item(key = "market_watch_ticket") {
            MarketWatchAndTicketCard(
              uiState = uiState,
              onSelectSymbol = viewModel::selectSymbol,
              onLotChange = viewModel::onLotSizeChange,
              onOrderTypeChange = viewModel::selectOrderType,
              onPendingPriceChange = viewModel::onPendingPriceChange,
              onSlChange = viewModel::onSlChange,
              onTpChange = viewModel::onTpChange,
              onBuyClick = { viewModel.requestOrderConfirmation(OrderSide.BUY) },
              onSellClick = { viewModel.requestOrderConfirmation(OrderSide.SELL) },
            )
          }
        }

        val positions = uiState.accountSummary?.openPositions.orEmpty()
        item(key = "positions_header") {
          Text(
            text = "ACTIVE POSITIONS (${positions.size})",
            style = MaterialTheme.typography.labelMedium,
            color = GoldAccent,
            modifier = Modifier.padding(top = 4.dp),
          )
        }

        if (positions.isEmpty()) {
          item(key = "empty_positions") {
            EmptyBookCard(message = "No open positions. Use the order ticket to place a trade.")
          }
        } else {
          items(positions, key = { "pos_${it.ticket}" }) { pos ->
            PositionItemCard(
              position = pos,
              onModifyClick = { viewModel.openModifyDialog(pos) },
              onCloseClick = { viewModel.openCloseDialog(pos) },
            )
          }
        }

        val pendingOrders = uiState.accountSummary?.pendingOrders.orEmpty()
        if (ordersOnlyMode || pendingOrders.isNotEmpty()) {
          item(key = "pending_header") {
            Text(
              text = "PENDING ORDERS (${pendingOrders.size})",
              style = MaterialTheme.typography.labelMedium,
              color = GoldAccent,
              modifier = Modifier.padding(top = 4.dp),
            )
          }
          if (pendingOrders.isEmpty()) {
            item(key = "empty_pending") {
              EmptyBookCard(message = "No active LIMIT or STOP pending orders.")
            }
          } else {
            items(pendingOrders, key = { "ord_${it.ticket}" }) { order ->
              PendingOrderItemCard(
                order = order,
                onCancelClick = { viewModel.cancelPendingOrder(order.ticket) },
              )
            }
          }
        }
      }

      item(key = "bottom_pad") { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }

  val confirmSide = uiState.pendingConfirmSide
  if (confirmSide != null) {
    OrderConfirmDialog(
      side = confirmSide,
      symbol = uiState.selectedSymbol,
      volume = uiState.lotSizeInput,
      orderType = uiState.orderType,
      sl = uiState.slInput,
      tp = uiState.tpInput,
      onDismiss = viewModel::dismissOrderConfirmation,
      onConfirm = viewModel::confirmAndSubmitOrder,
    )
  }

  val editingPos = uiState.editingPosition
  if (editingPos != null) {
    ModifyPositionDialog(
      position = editingPos,
      onDismiss = viewModel::dismissModifyDialog,
      onSave = { sl, tp -> viewModel.submitModifyPosition(editingPos.ticket, sl, tp) },
    )
  }

  val closingPos = uiState.closingPosition
  if (closingPos != null) {
    ClosePositionDialog(
      position = closingPos,
      onDismiss = viewModel::dismissCloseDialog,
      onCloseConfirm = { partial -> viewModel.submitClosePosition(closingPos.ticket, partial) },
    )
  }

  if (uiState.showTelegramSheet) {
    TelegramSettingsSheet(
      telegramStatus = uiState.telegramStatus,
      isUpdating = uiState.isUpdatingTelegram,
      isSendingTest = uiState.isSendingTelegramTest,
      onDismiss = viewModel::dismissTelegramSheet,
      onSavePreferences = viewModel::updateTelegramPreferences,
      onSendTestPing = { viewModel.sendTelegramTestMessage() },
    )
  }
}

@Composable
private fun StatusBanner(
  message: String,
  isError: Boolean,
  onDismiss: () -> Unit,
) {
  val bg = if (isError) CrimsonContainer else EmeraldContainer
  val fg = if (isError) CrimsonError else EmeraldPrimary
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = bg,
    border = BorderStroke(1.dp, fg.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = fg,
        modifier = Modifier.weight(1f),
      )
      IconButton(onClick = onDismiss) {
        Icon(
          imageVector = Icons.Filled.Close,
          contentDescription = "Dismiss message",
          tint = fg,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun EmptyBookCard(message: String) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.CandlestickChart,
        contentDescription = null,
        tint = TextMuted,
        modifier = Modifier.size(28.dp),
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
    }
  }
}
