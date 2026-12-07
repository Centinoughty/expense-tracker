package com.expensetracker.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expensetracker.app.data.BudgetNotificationHelper
import com.expensetracker.app.data.DatabaseBackupExporter
import com.expensetracker.app.data.ProfileImageStorage
import com.expensetracker.app.ui.screens.DetailsHubScreen
import com.expensetracker.app.ui.screens.QuickExpenseScreen
import com.expensetracker.app.ui.state.DetailsTab
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.state.SettingsSubPage
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.ExpenseTrackerTheme
import com.expensetracker.app.ui.theme.TextWhite
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as ExpenseTrackerApp
        MainViewModel.Factory(
            repository = app.repository,
            configStore = app.configPreferences
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BudgetNotificationHelper.ensureChannel(applicationContext)
        enableEdgeToEdge()
        setContent {
            ExpenseTrackerTheme {
                ExpenseTrackerRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun ExpenseTrackerRoot(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDetailsView by rememberSaveable { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val view = LocalView.current

    val profilePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                ProfileImageStorage.saveProfileImage(context, uri).fold(
                    onSuccess = { savedPath ->
                        viewModel.onProfileImageUpdated(savedPath, "Profile photo updated")
                    },
                    onFailure = { err ->
                        viewModel.notifyMessage(err.message ?: "Failed to load selected image")
                    }
                )
            }
        }
    }

    var hasNotificationPermission by remember {
        mutableStateOf(BudgetNotificationHelper.hasNotificationPermission(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        if (!granted) {
            viewModel.notifyMessage("Notification permission denied; budget warnings won't appear in status bar")
        }
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Keep system bar icons white against the pure-black background across both views
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }

    fun performBackupExport() {
        coroutineScope.launch {
            viewModel.setExportingBackup(true)
            val result = DatabaseBackupExporter.exportToDownloads(context)
            viewModel.setExportingBackup(false)
            result.fold(
                onSuccess = { savedPath ->
                    viewModel.notifyMessage("Backup saved to $savedPath")
                },
                onFailure = { err ->
                    viewModel.notifyMessage(err.message ?: "Backup export failed")
                }
            )
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            performBackupExport()
        } else {
            viewModel.notifyMessage("Storage permission is required to export to Downloads/expense-tracker")
        }
    }

    fun triggerBackupExport() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            performBackupExport()
        } else {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                performBackupExport()
            } else {
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.budgetAlerts.collectLatest { alerts ->
            val currency = viewModel.uiState.value.userSettings.currencySymbol
            val posted = BudgetNotificationHelper.showBudgetAlerts(context, alerts, currency)
            if (!posted && alerts.isNotEmpty()) {
                val first = alerts.first()
                snackbarHostState.showSnackbar("${first.title}: ${first.formatMessage(currency)}")
            }
        }
    }

    BackHandler(enabled = showDetailsView) {
        if (state.selectedDetailsTab == DetailsTab.SETTINGS &&
            state.settingsSubPage != SettingsSubPage.MENU
        ) {
            viewModel.openSettingsSubPage(SettingsSubPage.MENU)
        } else {
            showDetailsView = false
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Black,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            Crossfade(
                targetState = showDetailsView,
                animationSpec = tween(durationMillis = 180),
                label = "viewFlip"
            ) { isDetails ->
                if (!isDetails) {
                    QuickExpenseScreen(
                        state = state,
                        onAmountChanged = viewModel::onExpenseAmountChanged,
                        onTagChanged = viewModel::onExpenseTagChanged,
                        onSubmitExpense = viewModel::submitExpense
                    )
                } else {
                    DetailsHubScreen(
                        state = state,
                        hasNotificationPermission = hasNotificationPermission,
                        onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                        onSelectTab = viewModel::selectDetailsTab,
                        onTransactionFilterSelected = viewModel::onTransactionFilterSelected,
                        onTransactionSearchQueryChanged = viewModel::onTransactionSearchQueryChanged,
                        onDateFilterPresetSelected = viewModel::onDateFilterPresetSelected,
                        onCustomDateRangeSelected = viewModel::onCustomDateRangeSelected,
                        onDeleteTransaction = viewModel::deleteTransaction,
                        onLoadMoreTransactions = viewModel::loadNextTransactionsPage,
                        onIncomeAmountChanged = viewModel::onIncomeAmountChanged,
                        onIncomeSourceChanged = viewModel::onIncomeSourceChanged,
                        onSubmitIncome = viewModel::submitIncome,
                        onSelectAnalyticsPeriod = viewModel::selectAnalyticsPeriod,
                        onStepAnalyticsPeriod = viewModel::stepAnalyticsPeriod,
                        onSelectAnalyticsViewMode = viewModel::selectAnalyticsViewMode,
                        onOpenBudgetManagement = {
                            requestNotificationPermissionIfNeeded()
                            viewModel.openBudgetManagement()
                        },
                        onOpenSettingsSubPage = { subPage ->
                            if (subPage == SettingsSubPage.BUDGETS) {
                                requestNotificationPermissionIfNeeded()
                            }
                            viewModel.openSettingsSubPage(subPage)
                        },
                        onNameChanged = viewModel::onNameDraftChanged,
                        onPhoneChanged = viewModel::onPhoneDraftChanged,
                        onCurrencyChanged = viewModel::onCurrencyDraftChanged,
                        onPickProfileImage = {
                            profilePhotoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRemoveProfileImage = {
                            ProfileImageStorage.deleteProfileImage(state.profileImageDraft)
                            viewModel.onProfileImageUpdated("", "Profile photo removed")
                        },
                        onSaveProfile = viewModel::saveUserProfile,
                        onSelectCategoryTab = viewModel::selectCategoryManagementTab,
                        onAddCategory = viewModel::addCategory,
                        onEditCategory = viewModel::updateCategory,
                        onDeleteCategory = viewModel::deleteCategory,
                        onSaveMonthlyBudget = { catName, limit ->
                            requestNotificationPermissionIfNeeded()
                            viewModel.saveMonthlyBudget(catName, limit)
                        },
                        onDeleteBudget = viewModel::deleteBudget,
                        onExportBackup = ::triggerBackupExport
                    )
                }
            }

            // Single pinned switch button outside Crossfade so it never jerks between views
            IconButton(
                onClick = {
                    focusManager.clearFocus()
                    showDetailsView = !showDetailsView
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 8.dp, end = 16.dp)
                    .size(48.dp)
                    .semantics {
                        contentDescription = if (showDetailsView) {
                            "Switch to quick expense view"
                        } else {
                            "Switch to details view"
                        }
                    },
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = DarkCardSurface,
                    contentColor = TextWhite
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = "Flip view",
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
