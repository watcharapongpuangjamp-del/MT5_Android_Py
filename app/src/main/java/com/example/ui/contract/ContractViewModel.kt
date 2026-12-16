package com.example.ui.contract

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ConsoleTab {
  ENDPOINTS,
  MODELS,
  REPO_CI,
}

data class ContractConsoleUiState(
  val selectedTab: ConsoleTab = ConsoleTab.ENDPOINTS,
  val expandedEndpointId: String? = "auth_login",
  val expandedModelId: String? = "account_summary",
  val endpoints: List<EndpointSpec> = ContractCatalog.endpoints,
  val models: List<ModelSpec> = ContractCatalog.models,
  val ciJobs: List<CiJobSpec> = ContractCatalog.ciJobs,
  val monorepoTree: String = ContractCatalog.monorepoTree,
)

class ContractViewModel : ViewModel() {

  private val _uiState = MutableStateFlow(ContractConsoleUiState())
  val uiState: StateFlow<ContractConsoleUiState> = _uiState.asStateFlow()

  fun selectTab(tab: ConsoleTab) {
    _uiState.update { it.copy(selectedTab = tab) }
  }

  fun toggleEndpoint(endpointId: String) {
    _uiState.update { state ->
      val next = if (state.expandedEndpointId == endpointId) null else endpointId
      state.copy(expandedEndpointId = next)
    }
  }

  fun toggleModel(modelId: String) {
    _uiState.update { state ->
      val next = if (state.expandedModelId == modelId) null else modelId
      state.copy(expandedModelId = next)
    }
  }
}
