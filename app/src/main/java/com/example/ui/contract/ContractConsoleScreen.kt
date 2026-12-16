package com.example.ui.contract

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Api
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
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

@Composable
fun ContractConsoleScreen(
  viewModel: ContractViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  BoxWithConstraints(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(ObsidianBg, Color(0xFF0E1522), ObsidianBg)
          )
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
          ConsoleTab.entries.forEach { tab ->
            val selected = uiState.selectedTab == tab
            NavigationRailItem(
              selected = selected,
              onClick = { viewModel.selectTab(tab) },
              icon = { TabIcon(tab = tab, selected = selected) },
              label = { Text(tabLabel(tab), maxLines = 1) },
              colors =
                NavigationRailItemDefaults.colors(
                  selectedIconColor = EmeraldPrimary,
                  selectedTextColor = EmeraldPrimary,
                  indicatorColor = EmeraldContainer,
                  unselectedIconColor = TextSecondary,
                  unselectedTextColor = TextSecondary,
                ),
              modifier = Modifier.testTag("tab_${tab.name.lowercase()}"),
            )
          }
        }
        Scaffold(
          containerColor = Color.Transparent,
          contentWindowInsets = WindowInsets.safeDrawing,
        ) { innerPadding ->
          ConsoleBody(
            uiState = uiState,
            onToggleEndpoint = viewModel::toggleEndpoint,
            onToggleModel = viewModel::toggleModel,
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
            ConsoleTab.entries.forEach { tab ->
              val selected = uiState.selectedTab == tab
              NavigationBarItem(
                selected = selected,
                onClick = { viewModel.selectTab(tab) },
                icon = { TabIcon(tab = tab, selected = selected) },
                label = { Text(tabLabel(tab), maxLines = 1) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = EmeraldPrimary,
                    selectedTextColor = EmeraldPrimary,
                    indicatorColor = EmeraldContainer,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary,
                  ),
                modifier = Modifier.testTag("tab_${tab.name.lowercase()}"),
              )
            }
          }
        },
      ) { innerPadding ->
        ConsoleBody(
          uiState = uiState,
          onToggleEndpoint = viewModel::toggleEndpoint,
          onToggleModel = viewModel::toggleModel,
          modifier = Modifier.padding(innerPadding),
        )
      }
    }
  }
}

@Composable
private fun TabIcon(tab: ConsoleTab, selected: Boolean) {
  val icon =
    when (tab) {
      ConsoleTab.ENDPOINTS -> if (selected) Icons.Filled.Api else Icons.Outlined.Api
      ConsoleTab.MODELS -> if (selected) Icons.Filled.DataObject else Icons.Outlined.DataObject
      ConsoleTab.REPO_CI -> if (selected) Icons.Filled.AccountTree else Icons.Outlined.AccountTree
    }
  Icon(imageVector = icon, contentDescription = tabLabel(tab))
}

@Composable
private fun tabLabel(tab: ConsoleTab): String =
  when (tab) {
    ConsoleTab.ENDPOINTS -> stringResource(R.string.tab_endpoints)
    ConsoleTab.MODELS -> stringResource(R.string.tab_models)
    ConsoleTab.REPO_CI -> stringResource(R.string.tab_repo_ci)
  }

@Composable
private fun ConsoleBody(
  uiState: ContractConsoleUiState,
  onToggleEndpoint: (String) -> Unit,
  onToggleModel: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 840.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "header") { TerminalHeaderCard() }

      item(key = "topology") { ArchitectureTopologyBanner() }

      when (uiState.selectedTab) {
        ConsoleTab.ENDPOINTS -> {
          items(uiState.endpoints, key = { it.id }) { endpoint ->
            EndpointContractCard(
              spec = endpoint,
              expanded = uiState.expandedEndpointId == endpoint.id,
              onToggle = { onToggleEndpoint(endpoint.id) },
            )
          }
        }
        ConsoleTab.MODELS -> {
          items(uiState.models, key = { it.id }) { model ->
            ModelContractCard(
              spec = model,
              expanded = uiState.expandedModelId == model.id,
              onToggle = { onToggleModel(model.id) },
            )
          }
        }
        ConsoleTab.REPO_CI -> {
          item(key = "monorepo_tree") { MonorepoTreeCard(tree = uiState.monorepoTree) }
          items(uiState.ciJobs, key = { it.id }) { job -> CiPipelineCard(job = job) }
        }
      }

      item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun TerminalHeaderCard() {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Terminal,
          contentDescription = stringResource(R.string.app_name),
          tint = GoldAccent,
          modifier = Modifier.size(22.dp),
        )
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineMedium,
          color = TextPrimary,
        )
      }
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.terminal_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
    }

    Surface(
      shape = RoundedCornerShape(50),
      color = EmeraldContainer,
      border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
    ) {
      Text(
        text = stringResource(R.string.phase_badge),
        style = MaterialTheme.typography.labelSmall,
        color = EmeraldPrimary,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      )
    }
  }
}

@Composable
private fun ArchitectureTopologyBanner() {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier =
        Modifier.background(
            Brush.horizontalGradient(
              colors = listOf(ObsidianSurface, ObsidianSurfaceHigh, ObsidianSurface)
            )
          )
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "SYSTEM TOPOLOGY",
          style = MaterialTheme.typography.labelMedium,
          color = GoldAccent,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(
            modifier = Modifier.size(8.dp).clip(CircleShape).background(EmeraldPrimary)
          )
          Text(
            text = stringResource(R.string.status_contract_synced),
            style = MaterialTheme.typography.labelSmall,
            color = EmeraldPrimary,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        TopologyNode(
          title = "Android",
          subtitle = "Compose + Moshi",
          accent = EmeraldPrimary,
          modifier = Modifier.weight(1f),
        )
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowForward,
          contentDescription = null,
          tint = TextMuted,
          modifier = Modifier.padding(horizontal = 6.dp).size(16.dp),
        )
        TopologyNode(
          title = "FastAPI",
          subtitle = "REST + JWT + WS",
          accent = CyanStream,
          modifier = Modifier.weight(1f),
        )
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowForward,
          contentDescription = null,
          tint = TextMuted,
          modifier = Modifier.padding(horizontal = 6.dp).size(16.dp),
        )
        TopologyNode(
          title = "MT5 Core",
          subtitle = "Phase 2 Bridge",
          accent = GoldAccent,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun TopologyNode(
  title: String,
  subtitle: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(12.dp))
        .background(ObsidianBg.copy(alpha = 0.75f))
        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
        .padding(horizontal = 10.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = TextPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.labelSmall,
      color = accent,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun EndpointContractCard(
  spec: EndpointSpec,
  expanded: Boolean,
  onToggle: () -> Unit,
) {
  val (methodBg, methodFg) =
    when (spec.method) {
      HttpMethodBadge.POST -> EmeraldContainer to EmeraldPrimary
      HttpMethodBadge.GET -> CyanContainer to CyanStream
      HttpMethodBadge.DELETE -> CrimsonContainer to CrimsonError
      HttpMethodBadge.WS -> GoldContainer to AmberMethod
    }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, if (expanded) methodFg.copy(alpha = 0.5f) else ObsidianBorder),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onToggle)
        .testTag("endpoint_card_${spec.id}"),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = methodBg,
          border = BorderStroke(1.dp, methodFg.copy(alpha = 0.4f)),
        ) {
          Text(
            text = spec.method.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = methodFg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }

        Text(
          text = spec.path,
          style = MaterialTheme.typography.labelMedium,
          color = TextPrimary,
          modifier = Modifier.weight(1f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Icon(
          imageVector = if (spec.authRequired) Icons.Filled.Lock else Icons.Filled.LockOpen,
          contentDescription = if (spec.authRequired) "Bearer JWT required" else "Public auth endpoint",
          tint = if (spec.authRequired) GoldAccent else TextMuted,
          modifier = Modifier.size(16.dp),
        )

        Icon(
          imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = if (expanded) "Collapse endpoint" else "Expand endpoint",
          tint = TextSecondary,
          modifier = Modifier.size(20.dp),
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = spec.title,
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = spec.summary,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )

      AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
        exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(),
      ) {
        Column(
          modifier = Modifier.padding(top = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          HorizontalDivider(color = ObsidianBorder)
          SchemaCodeBlock(label = "REQUEST / HEADERS", code = spec.requestSchema)
          SchemaCodeBlock(label = "RESPONSE SCHEMA", code = spec.responseSchema)
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            spec.statusCodes.forEach { statusCode ->
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = ObsidianSurfaceHigh,
                border = BorderStroke(1.dp, ObsidianBorder),
              ) {
                Text(
                  text = statusCode,
                  style = MaterialTheme.typography.labelSmall,
                  color = TextSecondary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SchemaCodeBlock(label: String, code: String) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = TextMuted,
    )
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(ObsidianBg)
          .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
          .padding(12.dp)
    ) {
      Text(
        text = code,
        style = MaterialTheme.typography.labelSmall,
        color = CyanStream,
      )
    }
  }
}

@Composable
private fun ModelContractCard(
  spec: ModelSpec,
  expanded: Boolean,
  onToggle: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, if (expanded) EmeraldPrimary.copy(alpha = 0.5f) else ObsidianBorder),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onToggle)
        .testTag("model_card_${spec.id}"),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = spec.name,
            style = MaterialTheme.typography.titleMedium,
            color = EmeraldPrimary,
          )
          Text(
            text = spec.role,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
        Icon(
          imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = if (expanded) "Collapse model" else "Expand model",
          tint = TextSecondary,
        )
      }

      AnimatedVisibility(visible = expanded) {
        Column(
          modifier = Modifier.padding(top = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          HorizontalDivider(color = ObsidianBorder)
          spec.fields.forEach { field ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .background(ObsidianBg)
                  .padding(horizontal = 10.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = field.jsonKey,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1.1f),
              )
              Text(
                text = field.kotlinType,
                style = MaterialTheme.typography.labelSmall,
                color = GoldAccent,
                modifier = Modifier.weight(0.9f),
              )
              Text(
                text = field.pythonType,
                style = MaterialTheme.typography.labelSmall,
                color = CyanStream,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MonorepoTreeCard(tree: String) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = "MONOREPO STRUCTURE",
        style = MaterialTheme.typography.labelMedium,
        color = GoldAccent,
      )
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianBg)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
            .padding(12.dp)
      ) {
        Text(
          text = tree,
          style = MaterialTheme.typography.labelSmall,
          color = TextPrimary,
        )
      }
    }
  }
}

@Composable
private fun CiPipelineCard(job: CiJobSpec) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = job.name,
          style = MaterialTheme.typography.titleMedium,
          color = EmeraldPrimary,
        )
        Text(
          text = job.runner,
          style = MaterialTheme.typography.labelSmall,
          color = CyanStream,
        )
      }
      HorizontalDivider(color = ObsidianBorder)
      job.steps.forEach { step ->
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = EmeraldPrimary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = step,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
      }
    }
  }
}
