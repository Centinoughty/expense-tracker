package com.expensetracker.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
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
import com.expensetracker.app.data.BiometricAuthHelper
import com.expensetracker.app.data.BudgetNotificationHelper
import com.expensetracker.app.data.DatabaseBackupExporter
import com.expensetracker.app.data.ProfileImageStorage
import com.expensetracker.app.ui.screens.AppLockScreen
import com.expensetracker.app.ui.screens.DetailsHubScreen
import com.expensetracker.app.ui.screens.QuickExpenseScreen
import com.expensetracker.app.ui.state.DetailsTab
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.state.ProfileSubPage
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.ExpenseTrackerTheme
import com.expensetracker.app.ui.theme.TextWhite
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    internal var awaitingExternalPickerResult = false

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

    override fun onStart() {
        super.onStart()
        if (awaitingExternalPickerResult) {
            awaitingExternalPickerResult = false
            viewModel.recordUserActivity()
        } else {
            viewModel.checkInactivityAndLock()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!awaitingExternalPickerResult && !isChangingConfigurations) {
            viewModel.onAppBackgrounded()
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        viewModel.recordUserActivity()
    }
}

private class OpenBackupDocumentContract : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent {
        return super.createIntent(context, input).apply {
            val initialUri = Uri.parse(
                "content://com.android.externalstorage.documents/document/primary%3ADownload%2Fexpense-tracker"
            )
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
        }
    }
}

@Composable
private fun ExpenseTrackerRoot(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val activity = context as? Activity
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    val isBiometricAvailable = remember(context) { BiometricAuthHelper.isBiometricAvailable(context) }

    fun promptBiometricUnlock() {
        val hostActivity = activity ?: return
        BiometricAuthHelper.authenticate(
            activity = hostActivity,
            title = "Unlock Expense Tracker",
            subtitle = "Confirm your fingerprint to continue",
            negativeLabel = if (state.isPinEnabled) "Use PIN" else "Cancel",
            onSuccess = viewModel::unlockWithBiometric,
            onNegativeOrError = { err ->
                if (!err.isNullOrBlank()) {
                    viewModel.notifyMessage(err)
                }
            }
        )
    }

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
            (activity as? MainActivity)?.awaitingExternalPickerResult = true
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
                    viewModel.markBackupExported()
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
                (activity as? MainActivity)?.awaitingExternalPickerResult = true
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = OpenBackupDocumentContract()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            viewModel.setImportingBackup(true)
            val stagedResult = DatabaseBackupExporter.stageImportFromUri(context, uri)
            stagedResult.fold(
                onSuccess = { stagedFile ->
                    try {
                        viewModel.importBackupFromFile(stagedFile.absolutePath)
                    } finally {
                        runCatching { stagedFile.delete() }
                    }
                },
                onFailure = { err ->
                    viewModel.setImportingBackup(false)
                    viewModel.notifyMessage(err.message ?: "Unable to read selected backup file")
                }
            )
        }
    }

    fun triggerBackupImport() {
        viewModel.requestBackupImport {
            (activity as? MainActivity)?.awaitingExternalPickerResult = true
            importBackupLauncher.launch(arrayOf("*/*"))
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

    LaunchedEffect(viewModel) {
        viewModel.recurringReminders.collectLatest { reminders ->
            val currency = viewModel.uiState.value.userSettings.currencySymbol
            val posted = BudgetNotificationHelper.showRecurringReminders(context, reminders, currency)
            if (!posted && reminders.isNotEmpty()) {
                val first = reminders.first()
                snackbarHostState.showSnackbar("Recurring reminder tomorrow: ${first.title}")
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.creditCardReminders.collectLatest { reminders ->
            val currency = viewModel.uiState.value.userSettings.currencySymbol
            val posted = BudgetNotificationHelper.showCreditCardReminders(context, reminders, currency)
            if (!posted && reminders.isNotEmpty()) {
                val first = reminders.first()
                val whenText = if (first.daysRemaining == 1) "tomorrow" else "in ${first.daysRemaining} days"
                snackbarHostState.showSnackbar("Card bill due $whenText: ${first.accountName}")
            }
        }
    }

    BackHandler(enabled = state.showDetailsView) {
        if (state.selectedDetailsTab == DetailsTab.PROFILE &&
            state.profileSubPage != ProfileSubPage.MENU
        ) {
            viewModel.navigateBackFromProfileSubPage()
        } else {
            viewModel.setShowDetailsView(false)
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
        if (state.isAppLocked) {
            AppLockScreen(
                isPinEnabled = state.isPinEnabled,
                isBiometricEnabled = state.isBiometricEnabled,
                errorMessage = state.lockError,
                onPinSubmitted = viewModel::unlockWithPin,
                onClearError = viewModel::clearLockError,
                onTriggerBiometric = ::promptBiometricUnlock
            )
            return@Scaffold
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Crossfade(
                targetState = state.showDetailsView,
                animationSpec = tween(durationMillis = 180),
                label = "viewFlip"
            ) { isDetails ->
                if (!isDetails) {
                    QuickExpenseScreen(
                        state = state,
                        onAmountChanged = viewModel::onExpenseAmountChanged,
                        onEvaluateAmount = viewModel::evaluateExpenseAmountExpression,
                        onTagChanged = viewModel::onExpenseTagChanged,
                        onNoteChanged = viewModel::onExpenseNoteChanged,
                        onSubmitExpense = viewModel::submitExpense,
                        onSelectAccount = viewModel::selectQuickAccount
                    )
                } else {
                    DetailsHubScreen(
                        state = state,
                        hasNotificationPermission = hasNotificationPermission,
                        isBiometricAvailable = isBiometricAvailable,
                        onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                        onSelectTab = viewModel::selectDetailsTab,
                        onTransactionFilterSelected = viewModel::onTransactionFilterSelected,
                        onTransactionSearchQueryChanged = viewModel::onTransactionSearchQueryChanged,
                        onDateFilterPresetSelected = viewModel::onDateFilterPresetSelected,
                        onCustomDateRangeSelected = viewModel::onCustomDateRangeSelected,
                        onUpdateTransaction = viewModel::updateTransaction,
                        onDeleteTransaction = viewModel::deleteTransaction,
                        onLoadMoreTransactions = viewModel::loadNextTransactionsPage,
                        onIncomeAmountChanged = viewModel::onIncomeAmountChanged,
                        onIncomeSourceChanged = viewModel::onIncomeSourceChanged,
                        onIncomeNoteChanged = viewModel::onIncomeNoteChanged,
                        onClearIncomeForm = viewModel::clearIncomeForm,
                        onSubmitIncomeToAccount = { accountId, onSuccess ->
                            viewModel.submitIncome(accountId = accountId, onSuccess = onSuccess)
                        },
                        onTransferBetweenWallets = viewModel::transferBetweenWallets,
                        onSetCreditCardPlannedAccount = viewModel::setCreditCardPlannedAccount,
                        onSettleCreditCard = viewModel::settleCreditCard,
                        onClearMoneyError = viewModel::clearMoneyError,
                        onOpenDebtManagement = viewModel::openDebtManagement,
                        onShowMessage = viewModel::notifyMessage,
                        onSelectAnalyticsPeriod = viewModel::selectAnalyticsPeriod,
                        onStepAnalyticsPeriod = viewModel::stepAnalyticsPeriod,
                        onSelectAnalyticsViewMode = viewModel::selectAnalyticsViewMode,
                        onOpenBudgetManagement = {
                            requestNotificationPermissionIfNeeded()
                            viewModel.openBudgetManagement()
                        },
                        onOpenProfileSubPage = { subPage ->
                            if (subPage == ProfileSubPage.BUDGETS || subPage == ProfileSubPage.RECURRING) {
                                requestNotificationPermissionIfNeeded()
                            }
                            viewModel.openProfileSubPage(subPage)
                        },
                        onNavigateBackFromProfileSubPage = viewModel::navigateBackFromProfileSubPage,
                        onSaveUserName = viewModel::saveUserName,
                        onCurrencyChanged = viewModel::updateCurrencySymbol,
                        onPickProfileImage = {
                            (activity as? MainActivity)?.awaitingExternalPickerResult = true
                            profilePhotoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRemoveProfileImage = {
                            ProfileImageStorage.deleteProfileImage(state.profileImageDraft)
                            viewModel.onProfileImageUpdated("", "Profile photo removed")
                        },
                        onAddAccount = viewModel::addAccount,
                        onEditAccount = viewModel::updateAccount,
                        onAddCreditCardAccount = { name, short, limit, billDay, settleDay, plannedId ->
                            requestNotificationPermissionIfNeeded()
                            viewModel.addCreditCardAccount(
                                rawName = name,
                                rawShortName = short,
                                rawCreditLimit = limit,
                                rawBillingDay = billDay,
                                rawSettlementDay = settleDay,
                                plannedSettlementAccountId = plannedId
                            )
                        },
                        onEditCreditCardAccount = { id, name, short, limit, billDay, settleDay, plannedId ->
                            requestNotificationPermissionIfNeeded()
                            viewModel.updateCreditCardAccount(
                                accountId = id,
                                rawName = name,
                                rawShortName = short,
                                rawCreditLimit = limit,
                                rawBillingDay = billDay,
                                rawSettlementDay = settleDay,
                                plannedSettlementAccountId = plannedId
                            )
                        },
                        onSetDefaultAccount = viewModel::setDefaultAccount,
                        onSetAccountActive = viewModel::setAccountActive,
                        onMoveAccount = viewModel::moveAccount,
                        onReorderAccounts = viewModel::reorderAccounts,
                        onDeleteAccount = viewModel::deleteAccount,
                        onRequestDeleteAccount = viewModel::requestDeleteAccount,
                        onDismissDeleteAccount = viewModel::dismissDeleteAccount,
                        onViewAccountDetails = viewModel::loadAccountDetails,
                        onLoadMoreAccountDetails = viewModel::loadMoreAccountDetails,
                        onDismissAccountDetails = viewModel::clearAccountDetails,
                        onAddDebtBorrowing = viewModel::addDebtBorrowing,
                        onRecordDebtRepayment = viewModel::recordDebtRepayment,
                        onDeleteDebtBorrowing = viewModel::deleteDebtBorrowing,
                        onClearDebtError = viewModel::clearDebtError,
                        onAddRecurring = { title, type, rawAmount, interval, count, startDate, accountId ->
                            requestNotificationPermissionIfNeeded()
                            viewModel.addRecurringTransaction(
                                title = title,
                                type = type,
                                rawAmount = rawAmount,
                                interval = interval,
                                intervalCount = count,
                                startDate = startDate,
                                accountId = accountId
                            )
                        },
                        onDeleteRecurring = viewModel::deleteRecurringTransaction,
                        onSelectCategoryTab = viewModel::selectCategoryManagementTab,
                        onAddCategory = viewModel::addCategory,
                        onEditCategory = viewModel::updateCategory,
                        onDeleteCategory = viewModel::deleteCategory,
                        onSaveMonthlyBudget = { catName, limit ->
                            requestNotificationPermissionIfNeeded()
                            viewModel.saveMonthlyBudget(catName, limit)
                        },
                        onDeleteBudget = viewModel::deleteBudget,
                        onVerifyCurrentPin = viewModel::verifyCurrentPin,
                        onSetSecurityPin = viewModel::setSecurityPin,
                        onRemoveSecurityPin = viewModel::removeSecurityPin,
                        onRequestBiometricToggle = { enable ->
                            if (!enable) {
                                viewModel.setBiometricEnabled(false)
                            } else if (!state.isPinEnabled) {
                                viewModel.notifyMessage("Set a 4-digit PIN first to enable fingerprint unlock")
                            } else {
                                val hostActivity = activity
                                if (hostActivity == null || !isBiometricAvailable) {
                                    viewModel.notifyMessage("Biometric authentication is not available")
                                } else {
                                    BiometricAuthHelper.authenticate(
                                        activity = hostActivity,
                                        title = "Enable Fingerprint Unlock",
                                        subtitle = "Verify your fingerprint to turn on app lock",
                                        negativeLabel = "Cancel",
                                        onSuccess = { viewModel.setBiometricEnabled(true) },
                                        onNegativeOrError = { err ->
                                            if (!err.isNullOrBlank()) viewModel.notifyMessage(err)
                                        }
                                    )
                                }
                            }
                        },
                        onSetAutoLockTimeoutMs = viewModel::setAutoLockTimeoutMs,
                        onDeleteAllAppData = {
                            viewModel.deleteAllAppData(
                                onBeforeReset = {
                                    ProfileImageStorage.deleteProfileImage(state.profileImageDraft)
                                }
                            )
                        },
                        onExportBackup = ::triggerBackupExport,
                        onImportBackup = ::triggerBackupImport
                    )
                }
            }

            // Single pinned switch button outside Crossfade so it never jerks between views
            IconButton(
                onClick = {
                    focusManager.clearFocus()
                    viewModel.toggleShowDetailsView()
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 8.dp, end = 16.dp)
                    .size(48.dp)
                    .semantics {
                        contentDescription = if (state.showDetailsView) {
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
