package com.example.ui.trading

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CandleDto
import com.example.data.model.CandleTimeframe
import com.example.data.model.MarketTickDto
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
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberEnd
import com.patrykandpatrick.vico.compose.cartesian.layer.continuous
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberCandlestickCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.compose.common.shader.verticalGradient
import com.patrykandpatrick.vico.core.cartesian.AutoScrollCondition
import com.patrykandpatrick.vico.core.cartesian.Scroll
import com.patrykandpatrick.vico.core.cartesian.Zoom
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.candlestickSeries
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import com.patrykandpatrick.vico.core.cartesian.layer.CandlestickCartesianLayer
import com.patrykandpatrick.vico.core.cartesian.layer.CandlestickCartesianLayer.Candle
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.core.cartesian.layer.absolute
import com.patrykandpatrick.vico.core.cartesian.layer.asWick
import com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.core.cartesian.marker.CartesianMarkerVisibilityListener
import com.patrykandpatrick.vico.core.cartesian.marker.DefaultCartesianMarker
import com.patrykandpatrick.vico.core.common.data.ExtraStore
import com.patrykandpatrick.vico.core.common.shader.ShaderProvider
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun MarketChartCard(
  symbol: String,
  chartMode: ChartMode,
  timeframe: CandleTimeframe,
  candles: List<CandleDto>,
  activeTick: MarketTickDto?,
  isLoading: Boolean,
  inspectedCandleIndex: Int?,
  onSelectMode: (ChartMode) -> Unit,
  onSelectTimeframe: (CandleTimeframe) -> Unit,
  onInspectCandle: (Int?) -> Unit,
  onRefreshChart: () -> Unit,
) {
  val inspectedCandle =
    inspectedCandleIndex?.let { idx -> candles.getOrNull(idx) } ?: candles.lastOrNull()
  val firstCandle = candles.firstOrNull()
  val pctChange =
    if (firstCandle != null && inspectedCandle != null && firstCandle.open > 0.0) {
      ((inspectedCandle.close - firstCandle.open) / firstCandle.open) * 100.0
    } else {
      0.0
    }

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianBorder),
    modifier = Modifier.fillMaxWidth().testTag("market_chart_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "$symbol • ${timeframe.label}",
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
              fontWeight = FontWeight.Bold,
            )
            if (candles.isNotEmpty()) {
              val isUp = pctChange >= 0.0
              val badgeColor = if (isUp) EmeraldPrimary else CrimsonError
              val badgeBg = if (isUp) EmeraldContainer else ObsidianBg
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeBg,
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
              ) {
                val sign = if (isUp) "+" else ""
                Text(
                  text = "$sign${String.format(Locale.US, "%.2f", pctChange)}%",
                  style = MaterialTheme.typography.labelSmall,
                  color = badgeColor,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }
          val livePrice = activeTick?.bid ?: inspectedCandle?.close
          Text(
            text =
              if (livePrice != null) "Live Bid: ${formatChartPrice(symbol, livePrice)}"
              else "Awaiting historical bars...",
            style = MaterialTheme.typography.bodySmall,
            color = CyanStream,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ChartModeChip(
            label = "Candles",
            icon = Icons.Filled.CandlestickChart,
            selected = chartMode == ChartMode.CANDLESTICK,
            onClick = { onSelectMode(ChartMode.CANDLESTICK) },
            testTag = "chart_mode_candlestick",
          )
          ChartModeChip(
            label = "Line",
            icon = Icons.Filled.ShowChart,
            selected = chartMode == ChartMode.LINE,
            onClick = { onSelectMode(ChartMode.LINE) },
            testTag = "chart_mode_line",
          )
          IconButton(onClick = onRefreshChart, modifier = Modifier.testTag("refresh_chart_button")) {
            Icon(
              imageVector = Icons.Filled.Refresh,
              contentDescription = "Refresh chart data",
              tint = TextSecondary,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      if (inspectedCandle != null) {
        OhlcReadoutStrip(
          symbol = symbol,
          candle = inspectedCandle,
          isInspecting = inspectedCandleIndex != null,
        )
      }

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(230.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianBg)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
      ) {
        when {
          isLoading && candles.isEmpty() -> {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = EmeraldPrimary,
                strokeWidth = 2.dp,
              )
              Text(
                text = "Loading $symbol ${timeframe.label} candles...",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
              )
            }
          }
          candles.size < 2 -> {
            Text(
              text = "Select a symbol to inspect real-time candlesticks and trend lines.",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
            )
          }
          else -> {
            VicoInteractiveTradingChart(
              symbol = symbol,
              chartMode = chartMode,
              candles = candles,
              onInspectCandle = onInspectCandle,
            )
          }
        }
      }

      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
      ) {
        items(CandleTimeframe.entries, key = { it.name }) { tf ->
          val selected = tf == timeframe
          FilterChip(
            selected = selected,
            onClick = { onSelectTimeframe(tf) },
            label = { Text(tf.label, style = MaterialTheme.typography.labelSmall) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = GoldContainer,
                selectedLabelColor = GoldAccent,
                containerColor = ObsidianBg,
                labelColor = TextSecondary,
              ),
            modifier = Modifier.heightIn(min = 48.dp).testTag("timeframe_chip_${tf.name}"),
          )
        }
      }
    }
  }
}

@Composable
private fun ChartModeChip(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    leadingIcon = {
      Icon(
        imageVector = icon,
        contentDescription = label,
        modifier = Modifier.size(15.dp),
      )
    },
    label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
    colors =
      FilterChipDefaults.filterChipColors(
        selectedContainerColor = CyanContainer,
        selectedLabelColor = CyanStream,
        selectedLeadingIconColor = CyanStream,
        containerColor = ObsidianBg,
        labelColor = TextSecondary,
        iconColor = TextSecondary,
      ),
    modifier = Modifier.heightIn(min = 48.dp).testTag(testTag),
  )
}

@Composable
private fun OhlcReadoutStrip(
  symbol: String,
  candle: CandleDto,
  isInspecting: Boolean,
) {
  val isBull = candle.close >= candle.open
  val tone = if (isBull) EmeraldPrimary else CrimsonError
  val shortTime = formatShortTimestamp(candle.timestamp)

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(ObsidianBg.copy(alpha = 0.8f))
        .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
        .padding(horizontal = 10.dp, vertical = 6.dp)
        .testTag("chart_ohlc_strip"),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = if (isInspecting) "@ $shortTime" else "Latest $shortTime",
      style = MaterialTheme.typography.labelSmall,
      color = if (isInspecting) GoldAccent else TextMuted,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OhlcPair("O", formatChartPrice(symbol, candle.open), TextSecondary)
      OhlcPair("H", formatChartPrice(symbol, candle.high), EmeraldPrimary)
      OhlcPair("L", formatChartPrice(symbol, candle.low), CrimsonError)
      OhlcPair("C", formatChartPrice(symbol, candle.close), tone)
    }
  }
}

@Composable
private fun OhlcPair(tag: String, value: String, color: Color) {
  Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(text = tag, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    Text(
      text = value,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun VicoInteractiveTradingChart(
  symbol: String,
  chartMode: ChartMode,
  candles: List<CandleDto>,
  onInspectCandle: (Int?) -> Unit,
) {
  val modelProducer = remember(chartMode, symbol) { CartesianChartModelProducer() }
  val closes = remember(candles) { candles.map { it.close } }
  val smaSeries = remember(closes) { computeSma(closes, window = 8) }

  LaunchedEffect(candles, chartMode) {
    val xs = candles.indices.map { it.toDouble() }
    modelProducer.runTransaction {
      if (chartMode == ChartMode.CANDLESTICK) {
        candlestickSeries(
          x = xs,
          opening = candles.map { it.open },
          closing = candles.map { it.close },
          low = candles.map { it.low },
          high = candles.map { it.high },
        )
        lineSeries { series(xs, smaSeries) }
      } else {
        lineSeries { series(xs, closes) }
      }
    }
  }

  val rangeProvider = remember {
    object : CartesianLayerRangeProvider {
      override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore): Double {
        val span = (maxY - minY).coerceAtLeast(minY * 0.0005)
        return minY - span * 0.12
      }

      override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore): Double {
        val span = (maxY - minY).coerceAtLeast(maxY * 0.0005)
        return maxY + span * 0.12
      }
    }
  }

  val yValueFormatter =
    remember(symbol) {
      CartesianValueFormatter { _, value, _ -> formatChartPrice(symbol, value) }
    }
  val xValueFormatter =
    remember(candles) {
      CartesianValueFormatter { _, value, _ ->
        val idx = value.roundToInt().coerceIn(0, (candles.size - 1).coerceAtLeast(0))
        candles.getOrNull(idx)?.let { formatShortTimestamp(it.timestamp) } ?: ""
      }
    }

  val axisLabel =
    rememberTextComponent(
      color = TextMuted,
      textSize = 10.sp,
    )
  val guideline =
    rememberLineComponent(
      fill = fill(ObsidianBorder.copy(alpha = 0.55f)),
      thickness = 0.75.dp,
    )
  val endAxis =
    VerticalAxis.rememberEnd(
      line = null,
      label = axisLabel,
      tick = null,
      guideline = guideline,
      valueFormatter = yValueFormatter,
    )
  val bottomAxis =
    HorizontalAxis.rememberBottom(
      line = rememberLineComponent(fill = fill(ObsidianBorder), thickness = 1.dp),
      label = axisLabel,
      tick = null,
      guideline = null,
      valueFormatter = xValueFormatter,
      itemPlacer =
        remember {
          HorizontalAxis.ItemPlacer.aligned(
            spacing = { 10 },
            addExtremeLabelPadding = true,
          )
        },
    )

  val markerLabel =
    rememberTextComponent(
      color = TextPrimary,
      textSize = 11.sp,
      background =
        rememberShapeComponent(
          fill = fill(ObsidianSurfaceHigh),
          shape = CorneredShape.rounded(8f),
          strokeFill = fill(GoldAccent.copy(alpha = 0.7f)),
          strokeThickness = 1.dp,
        ),
    )
  val markerGuideline =
    rememberLineComponent(
      fill = fill(GoldAccent.copy(alpha = 0.65f)),
      thickness = 1.dp,
    )
  val marker =
    rememberDefaultCartesianMarker(
      label = markerLabel,
      labelPosition = DefaultCartesianMarker.LabelPosition.Top,
      valueFormatter =
        remember(symbol, candles) {
          DefaultCartesianMarker.ValueFormatter { _, targets ->
            val target = targets.firstOrNull() ?: return@ValueFormatter ""
            val idx = target.x.roundToInt().coerceIn(0, (candles.size - 1).coerceAtLeast(0))
            val bar = candles.getOrNull(idx) ?: return@ValueFormatter ""
            "${formatShortTimestamp(bar.timestamp)} • C ${formatChartPrice(symbol, bar.close)}"
          }
        },
      guideline = markerGuideline,
    )
  val markerListener =
    remember(candles.size) {
      object : CartesianMarkerVisibilityListener {
        override fun onShown(marker: CartesianMarker, targets: List<CartesianMarker.Target>) {
          val idx = targets.firstOrNull()?.x?.roundToInt()
          onInspectCandle(idx)
        }

        override fun onUpdated(marker: CartesianMarker, targets: List<CartesianMarker.Target>) {
          val idx = targets.firstOrNull()?.x?.roundToInt()
          onInspectCandle(idx)
        }

        override fun onHidden(marker: CartesianMarker) {
          onInspectCandle(null)
        }
      }
    }

  val scrollState =
    rememberVicoScrollState(
      initialScroll = Scroll.Absolute.End,
      autoScrollCondition = AutoScrollCondition.OnModelGrowth,
    )
  val zoomState =
    rememberVicoZoomState(
      zoomEnabled = true,
      initialZoom = remember { Zoom.x(26.0) },
      minZoom = remember { Zoom.min(Zoom.Content, Zoom.x(12.0)) },
      maxZoom = remember { Zoom.x(72.0) },
    )

  if (chartMode == ChartMode.CANDLESTICK) {
    val bullBody = rememberLineComponent(fill = fill(EmeraldPrimary), thickness = 7.dp)
    val bullWick = rememberLineComponent(fill = fill(EmeraldPrimary), thickness = 1.5.dp).asWick()
    val bearBody = rememberLineComponent(fill = fill(CrimsonError), thickness = 7.dp)
    val bearWick = rememberLineComponent(fill = fill(CrimsonError), thickness = 1.5.dp).asWick()
    val neutralBody = rememberLineComponent(fill = fill(GoldAccent), thickness = 7.dp)
    val neutralWick = rememberLineComponent(fill = fill(GoldAccent), thickness = 1.5.dp).asWick()

    val candlestickLayer =
      rememberCandlestickCartesianLayer(
        candleProvider =
          CandlestickCartesianLayer.CandleProvider.absolute(
            bullish = Candle(body = bullBody, topWick = bullWick, bottomWick = bullWick),
            neutral = Candle(body = neutralBody, topWick = neutralWick, bottomWick = neutralWick),
            bearish = Candle(body = bearBody, topWick = bearWick, bottomWick = bearWick),
          ),
        candleSpacing = 4.dp,
        rangeProvider = rangeProvider,
      )
    val smaOverlayLayer =
      rememberLineCartesianLayer(
        lineProvider =
          LineCartesianLayer.LineProvider.series(
            LineCartesianLayer.rememberLine(
              fill = LineCartesianLayer.LineFill.single(fill(GoldAccent.copy(alpha = 0.85f))),
              stroke = LineCartesianLayer.LineStroke.continuous(thickness = 1.5.dp),
            )
          ),
        rangeProvider = rangeProvider,
      )

    CartesianChartHost(
      chart =
        rememberCartesianChart(
          candlestickLayer,
          smaOverlayLayer,
          endAxis = endAxis,
          bottomAxis = bottomAxis,
          marker = marker,
          markerVisibilityListener = markerListener,
        ),
      modelProducer = modelProducer,
      scrollState = scrollState,
      zoomState = zoomState,
      modifier = Modifier.fillMaxWidth().height(214.dp).testTag("vico_candlestick_chart"),
    )
  } else {
    val trendUp = (candles.lastOrNull()?.close ?: 0.0) >= (candles.firstOrNull()?.open ?: 0.0)
    val lineColor = if (trendUp) EmeraldPrimary else CyanStream
    val areaGradient =
      ShaderProvider.verticalGradient(
        colors = arrayOf(lineColor.copy(alpha = 0.36f), Color.Transparent),
      )

    val lineLayer =
      rememberLineCartesianLayer(
        lineProvider =
          LineCartesianLayer.LineProvider.series(
            LineCartesianLayer.rememberLine(
              fill = LineCartesianLayer.LineFill.single(fill(lineColor)),
              stroke = LineCartesianLayer.LineStroke.continuous(thickness = 2.2.dp),
              areaFill = LineCartesianLayer.AreaFill.single(fill(areaGradient)),
            )
          ),
        rangeProvider = rangeProvider,
      )

    CartesianChartHost(
      chart =
        rememberCartesianChart(
          lineLayer,
          endAxis = endAxis,
          bottomAxis = bottomAxis,
          marker = marker,
          markerVisibilityListener = markerListener,
        ),
      modelProducer = modelProducer,
      scrollState = scrollState,
      zoomState = zoomState,
      modifier = Modifier.fillMaxWidth().height(214.dp).testTag("vico_line_chart"),
    )
  }
}

internal fun computeSma(values: List<Double>, window: Int): List<Double> {
  if (values.isEmpty()) return emptyList()
  val result = ArrayList<Double>(values.size)
  var runningSum = 0.0
  for (i in values.indices) {
    runningSum += values[i]
    if (i >= window) {
      runningSum -= values[i - window]
    }
    val count = minOf(i + 1, window)
    result.add(runningSum / count)
  }
  return result
}

private fun formatShortTimestamp(iso: String): String {
  val timePart = iso.substringAfter("T", "")
  return if (timePart.length >= 5) timePart.substring(0, 5) else iso.take(10)
}

private fun formatChartPrice(symbol: String, price: Double): String =
  when {
    symbol.contains("JPY") -> String.format(Locale.US, "%.3f", price)
    symbol.contains("XAU") -> String.format(Locale.US, "%.2f", price)
    symbol.contains("BTC") -> String.format(Locale.US, "%.1f", price)
    else -> String.format(Locale.US, "%.5f", price)
  }
