package com.example.ui.trading

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AccountSummaryResponse
import com.example.data.model.MarketTickDto
import com.example.data.model.OrderSide
import com.example.data.model.OrderType
import com.example.data.model.PendingOrderDto
import com.example.data.model.PositionDto
import com.example.data.model.TelegramAlertPreferences
import com.example.data.model.TelegramStatusResponse
import com.example.ui.theme.AmberMethod
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanStream
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun GatewayLoginCard(
  uiState: TradingUiState,
  onBaseUrlChange: (String) -> Unit,
  onAccountIdChange: (String) -> Unit,
  onPasswordChange: (String) -> Unit,
  onServerChange: (String) -> Unit,
  onConnectClick: () -> Unit,
) {
  var showPassword by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier =
        Modifier.background(
            Brush.verticalGradient(listOf(ObsidianSurfaceHigh, ObsidianSurface))
          )
          .padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Shield,
          contentDescription = null,
          tint = GoldAccent,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = "Connect to MT5 Gateway",
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
        )
      }
      Text(
        text =
          "Sign in with your MT5 account credentials to stream live quotes and execute orders.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )

      TerminalTextField(
        value = uiState.baseUrlInput,
        onValueChange = onBaseUrlChange,
        label = "Backend Gateway URL",
        placeholder = "http://10.0.2.2:8000",
        modifier = Modifier.testTag("login_base_url_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TerminalTextField(
          value = uiState.accountIdInput,
          onValueChange = onAccountIdChange,
          label = "MT5 Account ID",
          placeholder = "10020030",
          keyboardType = KeyboardType.Number,
          modifier = Modifier.weight(1f).testTag("login_account_input"),
        )
        TerminalTextField(
          value = uiState.serverInput,
          onValueChange = onServerChange,
          label = "Broker Server",
          placeholder = "MetaQuotes-Demo",
          modifier = Modifier.weight(1f).testTag("login_server_input"),
        )
      }

      OutlinedTextField(
        value = uiState.passwordInput,
        onValueChange = onPasswordChange,
        label = { Text("MT5 Password") },
        singleLine = true,
        visualTransformation =
          if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(onClick = { showPassword = !showPassword }) {
            Icon(
              imageVector =
                if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
              contentDescription = if (showPassword) "Hide password" else "Show password",
              tint = TextSecondary,
            )
          }
        },
        colors = terminalFieldColors(),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("login_password_input"),
      )

      Button(
        onClick = onConnectClick,
        enabled = !uiState.isConnecting,
        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("login_connect_button"),
      ) {
        if (uiState.isConnecting) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = ObsidianBg,
            strokeWidth = 2.dp,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Authenticating...", fontWeight = FontWeight.Bold)
        } else {
          Text("Connect & Start Stream", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
fun AccountHeaderCard(
  summary: AccountSummaryResponse?,
  connectionStatus: ConnectionStatus,
  reconnectAttempt: Int,
  telegramStatus: TelegramStatusResponse?,
  onOpenTelegramSettings: () -> Unit,
  onRefresh: () -> Unit,
  onDisconnect: () -> Unit,
) {
  val (statusText, statusColor, statusBg) =
    when (connectionStatus) {
      ConnectionStatus.CONNECTED ->
        Triple(stringResource(R.string.status_connected), EmeraldPrimary, EmeraldContainer)
      ConnectionStatus.RECONNECTING ->
        Triple(
          "${stringResource(R.string.status_reconnecting)} (#$reconnectAttempt)",
          AmberMethod,
          GoldContainer,
        )
      ConnectionStatus.CONNECTING ->
        Triple(stringResource(R.string.status_connecting), CyanStream, CyanContainer)
      ConnectionStatus.DISCONNECTED ->
        Triple(stringResource(R.string.status_disconnected), CrimsonError, CrimsonContainer)
    }

  val (tgLabel, tgColor, tgBg) =
    when {
      telegramStatus == null -> Triple("TG • Sync", TextSecondary, ObsidianBg)
      telegramStatus.enabled && telegramStatus.botConfigured ->
        Triple("TG • Active", CyanStream, CyanContainer)
      telegramStatus.botConfigured -> Triple("TG • Paused", AmberMethod, GoldContainer)
      else -> Triple("TG • Setup", TextSecondary, ObsidianBg)
    }

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianBorder),
    modifier = Modifier.fillMaxWidth().testTag("account_header_card"),
  ) {
    Column(
      modifier =
        Modifier.background(
            Brush.horizontalGradient(listOf(ObsidianSurface, ObsidianSurfaceHigh, ObsidianSurface))
          )
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text =
              if (summary != null) "ACCOUNT #${summary.accountId}" else "ACCOUNT LOADING...",
            style = MaterialTheme.typography.labelMedium,
            color = GoldAccent,
          )
          Text(
            text = summary?.server ?: "MT5 Gateway",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onRefresh, modifier = Modifier.testTag("refresh_account_button")) {
            Icon(
              imageVector = Icons.Filled.Refresh,
              contentDescription = "Refresh account",
              tint = TextSecondary,
              modifier = Modifier.size(20.dp),
            )
          }
          IconButton(onClick = onDisconnect, modifier = Modifier.testTag("logout_button")) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Logout,
              contentDescription = "Disconnect",
              tint = CrimsonError,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(50),
          color = statusBg,
          border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
          modifier = Modifier.testTag("connection_status_badge"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(statusColor))
            Text(
              text = "MT5 • $statusText",
              style = MaterialTheme.typography.labelSmall,
              color = statusColor,
            )
          }
        }

        Surface(
          onClick = onOpenTelegramSettings,
          shape = RoundedCornerShape(50),
          color = tgBg,
          border = BorderStroke(1.dp, tgColor.copy(alpha = 0.45f)),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("telegram_status_badge"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.NotificationsActive,
              contentDescription = "Open Telegram bot settings",
              tint = tgColor,
              modifier = Modifier.size(14.dp),
            )
            Text(text = tgLabel, style = MaterialTheme.typography.labelSmall, color = tgColor)
          }
        }
      }

      if (summary != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          MetricTile(
            label = "BALANCE (${summary.currency})",
            value = formatCurrency(summary.balance),
            valueColor = TextPrimary,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "EQUITY",
            value = formatCurrency(summary.equity),
            valueColor = if (summary.profit >= 0) EmeraldPrimary else CrimsonError,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "MARGIN LVL",
            value =
              if (summary.marginLevel > 0) "${String.format(Locale.US, "%.1f", summary.marginLevel)}%"
              else "—",
            valueColor = CyanStream,
            modifier = Modifier.weight(1f),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Free Margin: ${formatCurrency(summary.freeMargin)} ${summary.currency}",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
          val pnlPrefix = if (summary.profit >= 0) "+" else ""
          Text(
            text = "Floating PnL: $pnlPrefix${formatCurrency(summary.profit)}",
            style = MaterialTheme.typography.labelMedium,
            color = if (summary.profit >= 0) EmeraldPrimary else CrimsonError,
          )
        }
      }
    }
  }
}

@Composable
private fun MetricTile(
  label: String,
  value: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(12.dp))
        .background(ObsidianBg.copy(alpha = 0.75f))
        .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
        .padding(10.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    Text(
      text = value,
      style = MaterialTheme.typography.titleMedium,
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun MarketWatchAndTicketCard(
  uiState: TradingUiState,
  onSelectSymbol: (String) -> Unit,
  onLotChange: (String) -> Unit,
  onOrderTypeChange: (OrderType) -> Unit,
  onPendingPriceChange: (String) -> Unit,
  onSlChange: (String) -> Unit,
  onTpChange: (String) -> Unit,
  onBuyClick: () -> Unit,
  onSellClick: () -> Unit,
) {
  val activeTick = uiState.marketTicks[uiState.selectedSymbol]

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "MARKET WATCH & ORDER TICKET",
          style = MaterialTheme.typography.labelMedium,
          color = GoldAccent,
        )
        if (activeTick != null) {
          Text(
            text = "Spread: ${activeTick.spreadPoints} pts",
            style = MaterialTheme.typography.labelSmall,
            color = CyanStream,
          )
        }
      }

      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
      ) {
        items(uiState.watchlistSymbols, key = { it }) { symbol ->
          SymbolQuoteCard(
            symbol = symbol,
            tick = uiState.marketTicks[symbol],
            selected = uiState.selectedSymbol == symbol,
            onClick = { onSelectSymbol(symbol) },
          )
        }
      }

      HorizontalDivider(color = ObsidianBorder)

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OrderType.entries.forEach { type ->
          val selected = uiState.orderType == type
          FilterChip(
            selected = selected,
            onClick = { onOrderTypeChange(type) },
            label = { Text(type.name, style = MaterialTheme.typography.labelSmall) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = CyanContainer,
                selectedLabelColor = CyanStream,
                containerColor = ObsidianBg,
                labelColor = TextSecondary,
              ),
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        listOf("0.01", "0.05", "0.10", "0.50", "1.00").forEach { preset ->
          FilterChip(
            selected = uiState.lotSizeInput == preset,
            onClick = { onLotChange(preset) },
            label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = EmeraldContainer,
                selectedLabelColor = EmeraldPrimary,
                containerColor = ObsidianBg,
                labelColor = TextSecondary,
              ),
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TerminalTextField(
          value = uiState.lotSizeInput,
          onValueChange = onLotChange,
          label = "Volume (Lots)",
          placeholder = "0.10",
          keyboardType = KeyboardType.Decimal,
          modifier = Modifier.weight(1f).testTag("ticket_volume_input"),
        )
        if (uiState.orderType != OrderType.MARKET) {
          TerminalTextField(
            value = uiState.pendingPriceInput,
            onValueChange = onPendingPriceChange,
            label = "${uiState.orderType.name} Price",
            placeholder = activeTick?.ask?.toString() ?: "1.0850",
            keyboardType = KeyboardType.Decimal,
            modifier = Modifier.weight(1f).testTag("ticket_price_input"),
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TerminalTextField(
          value = uiState.slInput,
          onValueChange = onSlChange,
          label = "Stop Loss (SL)",
          placeholder = "Optional",
          keyboardType = KeyboardType.Decimal,
          modifier = Modifier.weight(1f).testTag("ticket_sl_input"),
        )
        TerminalTextField(
          value = uiState.tpInput,
          onValueChange = onTpChange,
          label = "Take Profit (TP)",
          placeholder = "Optional",
          keyboardType = KeyboardType.Decimal,
          modifier = Modifier.weight(1f).testTag("ticket_tp_input"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onSellClick,
          enabled = !uiState.isSubmittingOrder,
          colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = TextPrimary),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("sell_order_button"),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("SELL ${uiState.selectedSymbol}", fontWeight = FontWeight.Bold)
            if (activeTick != null) {
              Text(
                text = formatQuote(uiState.selectedSymbol, activeTick.bid),
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
        }

        Button(
          onClick = onBuyClick,
          enabled = !uiState.isSubmittingOrder,
          colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("buy_order_button"),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("BUY ${uiState.selectedSymbol}", fontWeight = FontWeight.Bold)
            if (activeTick != null) {
              Text(
                text = formatQuote(uiState.selectedSymbol, activeTick.ask),
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SymbolQuoteCard(
  symbol: String,
  tick: MarketTickDto?,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = if (selected) ObsidianSurfaceHigh else ObsidianBg,
    border = BorderStroke(1.dp, if (selected) EmeraldPrimary else ObsidianBorder),
    modifier =
      Modifier.width(136.dp)
        .heightIn(min = 72.dp)
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("quote_card_$symbol"),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = symbol,
          style = MaterialTheme.typography.labelMedium,
          color = if (selected) EmeraldPrimary else TextPrimary,
        )
        if (tick != null) {
          Text(
            text = "${tick.spreadPoints}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
        }
      }
      if (tick != null) {
        Text(
          text = "B ${formatQuote(symbol, tick.bid)}",
          style = MaterialTheme.typography.labelSmall,
          color = CrimsonError,
        )
        Text(
          text = "A ${formatQuote(symbol, tick.ask)}",
          style = MaterialTheme.typography.labelSmall,
          color = EmeraldPrimary,
        )
      } else {
        Text(
          text = "Awaiting tick...",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
      }
    }
  }
}

@Composable
fun PositionItemCard(
  position: PositionDto,
  onModifyClick: () -> Unit,
  onCloseClick: () -> Unit,
) {
  val isBuy = position.side == OrderSide.BUY
  val sideColor = if (isBuy) EmeraldPrimary else CrimsonError
  val sideBg = if (isBuy) EmeraldContainer else CrimsonContainer
  val pnlColor = if (position.profit >= 0) EmeraldPrimary else CrimsonError

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianBorder),
    modifier = Modifier.fillMaxWidth().testTag("position_card_${position.ticket}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(shape = RoundedCornerShape(6.dp), color = sideBg) {
            Text(
              text = "${position.side.name} ${position.volume}",
              style = MaterialTheme.typography.labelSmall,
              color = sideColor,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          Text(
            text = position.symbol,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
          Text(
            text = "#${position.ticket}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
        }
        val sign = if (position.profit >= 0) "+" else ""
        Text(
          text = "$sign${formatCurrency(position.profit)}",
          style = MaterialTheme.typography.titleMedium,
          color = pnlColor,
          fontWeight = FontWeight.Bold,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text =
            "${formatQuote(position.symbol, position.priceOpen)} → ${formatQuote(position.symbol, position.priceCurrent)}",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
        Text(
          text =
            "SL: ${position.sl?.let { formatQuote(position.symbol, it) } ?: "—"} | TP: ${position.tp?.let { formatQuote(position.symbol, it) } ?: "—"}",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onModifyClick,
          border = BorderStroke(1.dp, ObsidianBorder),
          shape = RoundedCornerShape(10.dp),
          modifier =
            Modifier.weight(1f).heightIn(min = 48.dp).testTag("modify_pos_${position.ticket}"),
        ) {
          Icon(
            imageVector = Icons.Filled.Edit,
            contentDescription = null,
            tint = GoldAccent,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Modify SL/TP", color = TextPrimary, style = MaterialTheme.typography.labelSmall)
        }
        OutlinedButton(
          onClick = onCloseClick,
          border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.5f)),
          shape = RoundedCornerShape(10.dp),
          modifier =
            Modifier.weight(1f).heightIn(min = 48.dp).testTag("close_pos_${position.ticket}"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = null,
            tint = CrimsonError,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Close", color = CrimsonError, style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}

@Composable
fun PendingOrderItemCard(
  order: PendingOrderDto,
  onCancelClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianBorder),
    modifier = Modifier.fillMaxWidth().testTag("pending_order_${order.ticket}"),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "${order.symbol} • ${order.side.name} ${order.orderType.name} ${order.volume}",
          style = MaterialTheme.typography.titleMedium,
          color = CyanStream,
        )
        Text(
          text =
            "@ ${formatQuote(order.symbol, order.priceOpen)} • SL: ${order.sl ?: "—"} / TP: ${order.tp ?: "—"}",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }
      OutlinedButton(
        onClick = onCancelClick,
        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.5f)),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Cancel", color = CrimsonError, style = MaterialTheme.typography.labelSmall)
      }
    }
  }
}

@Composable
fun OrderConfirmDialog(
  side: OrderSide,
  symbol: String,
  volume: String,
  orderType: OrderType,
  sl: String,
  tp: String,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = ObsidianSurface,
    title = { Text("Confirm ${side.name} Order", color = TextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Symbol: $symbol", color = TextSecondary)
        Text("Type: ${orderType.name} • Volume: $volume lots", color = TextSecondary)
        Text(
          "SL: ${sl.ifBlank { "None" }} • TP: ${tp.ifBlank { "None" }}",
          color = TextSecondary,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (side == OrderSide.BUY) EmeraldPrimary else CrimsonError,
            contentColor = if (side == OrderSide.BUY) ObsidianBg else TextPrimary,
          ),
        modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_execute_order_button"),
      ) {
        Text("Execute ${side.name}", fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Cancel", color = TextSecondary)
      }
    },
  )
}

@Composable
fun ModifyPositionDialog(
  position: PositionDto,
  onDismiss: () -> Unit,
  onSave: (sl: Double?, tp: Double?) -> Unit,
) {
  var slText by remember(position.ticket) { mutableStateOf(position.sl?.toString() ?: "") }
  var tpText by remember(position.ticket) { mutableStateOf(position.tp?.toString() ?: "") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = ObsidianSurface,
    title = { Text("Modify #${position.ticket} (${position.symbol})", color = TextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TerminalTextField(
          value = slText,
          onValueChange = { slText = it },
          label = "Stop Loss (0 or blank to clear)",
          placeholder = "e.g. 1.0800",
          keyboardType = KeyboardType.Decimal,
        )
        TerminalTextField(
          value = tpText,
          onValueChange = { tpText = it },
          label = "Take Profit (0 or blank to clear)",
          placeholder = "e.g. 1.0950",
          keyboardType = KeyboardType.Decimal,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            slText.takeIf { it.isNotBlank() }?.toDoubleOrNull() ?: 0.0,
            tpText.takeIf { it.isNotBlank() }?.toDoubleOrNull() ?: 0.0,
          )
        },
        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Save SL/TP", fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Cancel", color = TextSecondary)
      }
    },
  )
}

@Composable
fun ClosePositionDialog(
  position: PositionDto,
  onDismiss: () -> Unit,
  onCloseConfirm: (partialVolume: Double?) -> Unit,
) {
  var volumeText by remember(position.ticket) { mutableStateOf(position.volume.toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = ObsidianSurface,
    title = { Text("Close #${position.ticket} (${position.symbol})", color = TextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Open Volume: ${position.volume} lots. Enter full or partial volume to close.",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
        TerminalTextField(
          value = volumeText,
          onValueChange = { volumeText = it },
          label = "Close Volume",
          placeholder = position.volume.toString(),
          keyboardType = KeyboardType.Decimal,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val vol = volumeText.toDoubleOrNull()
          val partial = if (vol != null && vol < position.volume) vol else null
          onCloseConfirm(partial)
        },
        colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = TextPrimary),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Confirm Close", fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Cancel", color = TextSecondary)
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelegramSettingsSheet(
  telegramStatus: TelegramStatusResponse?,
  isUpdating: Boolean,
  isSendingTest: Boolean,
  onDismiss: () -> Unit,
  onSavePreferences: (TelegramAlertPreferences) -> Unit,
  onSendTestPing: () -> Unit,
) {
  val initial = telegramStatus?.preferences ?: TelegramAlertPreferences()
  var notifyOpen by remember(initial) { mutableStateOf(initial.notifyOrderOpen) }
  var notifyClose by remember(initial) { mutableStateOf(initial.notifyOrderClose) }
  var notifyMargin by remember(initial) { mutableStateOf(initial.notifyMarginWarning) }
  var notifyDaily by remember(initial) { mutableStateOf(initial.notifyDailySummary) }
  var thresholdText by remember(initial) {
    mutableStateOf(initial.marginWarningThresholdPct.toString())
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = ObsidianSurface,
    contentColor = TextPrimary,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).testTag("telegram_settings_sheet"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Two-Way Telegram Bot",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
          )
          val statusDesc =
            when {
              telegramStatus == null -> "Loading status..."
              telegramStatus.enabled && telegramStatus.botConfigured ->
                "Active • Polling ${telegramStatus.allowedChatCount} whitelisted chat(s)"
              telegramStatus.botConfigured ->
                "Configured • Set TELEGRAM_ENABLED=true in backend/.env"
              else -> "Not configured • Set TELEGRAM_BOT_TOKEN & Chat IDs"
            }
          Text(
            text = statusDesc,
            style = MaterialTheme.typography.bodySmall,
            color =
              if (telegramStatus?.enabled == true && telegramStatus.botConfigured) EmeraldPrimary
              else TextSecondary,
          )
        }
      }

      HorizontalDivider(color = ObsidianBorder)

      TelegramToggleRow(
        title = "Order Open Alerts",
        subtitle = "Notify when BUY/SELL or pending orders execute",
        checked = notifyOpen,
        onCheckedChange = { notifyOpen = it },
        testTag = "switch_notify_open",
      )
      TelegramToggleRow(
        title = "Position Closed Alerts",
        subtitle = "Realized PnL and updated account balance",
        checked = notifyClose,
        onCheckedChange = { notifyClose = it },
        testTag = "switch_notify_close",
      )
      TelegramToggleRow(
        title = "Margin & Disconnect Warnings",
        subtitle = "Alert on MT5 drop or Margin Level below threshold",
        checked = notifyMargin,
        onCheckedChange = { notifyMargin = it },
        testTag = "switch_notify_margin",
      )
      TelegramToggleRow(
        title = "Daily Trading Summary",
        subtitle = "End-of-day trades, win rate, and net PnL report",
        checked = notifyDaily,
        onCheckedChange = { notifyDaily = it },
        testTag = "switch_notify_daily",
      )

      TerminalTextField(
        value = thresholdText,
        onValueChange = { thresholdText = it },
        label = "Margin Warning Threshold (%)",
        placeholder = "150.0",
        keyboardType = KeyboardType.Decimal,
        modifier = Modifier.testTag("telegram_margin_threshold_input"),
      )

      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onSendTestPing,
          enabled = !isSendingTest && !isUpdating,
          border = BorderStroke(1.dp, CyanStream.copy(alpha = 0.6f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("telegram_test_ping_button"),
        ) {
          if (isSendingTest) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              color = CyanStream,
              strokeWidth = 2.dp,
            )
          } else {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Send,
              contentDescription = null,
              tint = CyanStream,
              modifier = Modifier.size(16.dp),
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text("Test Ping", color = CyanStream, fontWeight = FontWeight.SemiBold)
        }

        Button(
          onClick = {
            val threshold =
              (thresholdText.toDoubleOrNull() ?: 150.0).coerceIn(10.0, 1000.0)
            onSavePreferences(
              TelegramAlertPreferences(
                notifyOrderOpen = notifyOpen,
                notifyOrderClose = notifyClose,
                notifyMarginWarning = notifyMargin,
                notifyDailySummary = notifyDaily,
                marginWarningThresholdPct = threshold,
              )
            )
          },
          enabled = !isUpdating,
          colors =
            ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("telegram_save_button"),
        ) {
          if (isUpdating) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              color = ObsidianBg,
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(6.dp))
          }
          Text("Save Alerts", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun TelegramToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
      Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = ObsidianBg,
          checkedTrackColor = EmeraldPrimary,
          uncheckedThumbColor = TextSecondary,
          uncheckedTrackColor = ObsidianBg,
        ),
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
private fun TerminalTextField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  placeholder: String,
  modifier: Modifier = Modifier,
  keyboardType: KeyboardType = KeyboardType.Text,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    placeholder = { Text(placeholder, color = TextMuted) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    colors = terminalFieldColors(),
    shape = RoundedCornerShape(12.dp),
    modifier = modifier.fillMaxWidth(),
  )
}

@Composable
private fun terminalFieldColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = EmeraldPrimary,
    unfocusedBorderColor = ObsidianBorder,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = EmeraldPrimary,
    unfocusedLabelColor = TextSecondary,
    cursorColor = EmeraldPrimary,
    focusedContainerColor = ObsidianBg,
    unfocusedContainerColor = ObsidianBg,
  )

private fun formatCurrency(value: Double): String = String.format(Locale.US, "%.2f", value)

private fun formatQuote(symbol: String, price: Double): String =
  when {
    symbol.contains("JPY") -> String.format(Locale.US, "%.3f", price)
    symbol.contains("XAU") -> String.format(Locale.US, "%.2f", price)
    symbol.contains("BTC") -> String.format(Locale.US, "%.1f", price)
    else -> String.format(Locale.US, "%.5f", price)
  }
