package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.DirtyGuardDialog
import com.example.ui.components.SaveRecordDialog
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.RecordsScreen
import com.example.ui.state.GoldUiEvent
import com.example.ui.state.GoldViewModel
import com.example.ui.theme.GoldCalculatorTheme

private const val ROUTE_CALCULATOR = "calculator"
private const val ROUTE_RECORDS = "records"

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      GoldCalculatorTheme {
        val viewModel: GoldViewModel = viewModel()
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val savedRecords by viewModel.savedRecords.collectAsStateWithLifecycle()
        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }
        val context = LocalContext.current

        LaunchedEffect(Unit) {
          viewModel.events.collect { event ->
            when (event) {
              is GoldUiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
              is GoldUiEvent.NavigateToCalculator -> {
                navController.popBackStack(ROUTE_CALCULATOR, inclusive = false)
              }
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = ROUTE_CALCULATOR,
        ) {
          composable(ROUTE_CALCULATOR) {
            CalculatorScreen(
              uiState = uiState,
              snackbarHostState = snackbarHostState,
              onOuncePriceChanged = viewModel::onOuncePriceChanged,
              onUsdRateChanged = viewModel::onUsdRateChanged,
              onMakingFeeChanged = viewModel::onMakingFeeChanged,
              onKaratSelected = viewModel::onKaratSelected,
              onWeightChanged = viewModel::onWeightChanged,
              onAmountChanged = viewModel::onAmountChanged,
              onSwapMode = viewModel::onSwapConversionMode,
              onOldPurchaseChanged = viewModel::onOldPurchasePriceChanged,
              onNewRecordClick = viewModel::requestNewRecord,
              onSaveClick = viewModel::openSaveDialog,
              onRecordsClick = {
                navController.navigate(ROUTE_RECORDS) {
                  launchSingleTop = true
                }
              },
              onShareClick = {
                shareTextSummary(context, viewModel.buildShareTextForCurrent())
              },
            )
          }

          composable(ROUTE_RECORDS) {
            RecordsScreen(
              records = savedRecords,
              activeRecordId = uiState.activeRecordId,
              snackbarHostState = snackbarHostState,
              onBackClick = { navController.popBackStack() },
              onRecordClick = viewModel::requestLoadRecord,
              onShareRecord = { record ->
                shareTextSummary(context, viewModel.buildShareTextForRecord(record))
              },
              onDeleteRecord = viewModel::deleteRecord,
            )
          }
        }

        if (uiState.showSaveDialog) {
          SaveRecordDialog(
            initialTitle = uiState.activeRecordTitle,
            onConfirmSave = viewModel::saveCurrentRecord,
            onDismiss = viewModel::dismissSaveDialog,
          )
        }

        if (uiState.pendingGuardAction != null) {
          DirtyGuardDialog(
            onSaveAndProceed = viewModel::confirmGuardSaveAndProceed,
            onDiscardAndProceed = viewModel::discardGuardChangesAndProceed,
            onCancel = viewModel::dismissDirtyGuard,
          )
        }
      }
    }
  }
}

private fun shareTextSummary(context: Context, summaryText: String) {
  val sendIntent =
    Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, summaryText)
    }
  val chooser =
    Intent.createChooser(sendIntent, context.getString(R.string.share_chooser_title))
  context.startActivity(chooser)
}
