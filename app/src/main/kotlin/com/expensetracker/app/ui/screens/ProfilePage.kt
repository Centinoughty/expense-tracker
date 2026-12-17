package com.expensetracker.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationEndReason
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expensetracker.app.BuildConfig
import com.expensetracker.app.ui.components.formatCurrency
import com.expensetracker.app.ui.components.formatExpandedDate
import com.expensetracker.app.ui.components.formatExpandedLocalDate
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.state.ProfileSubPage
import com.expensetracker.app.ui.theme.AccentBlue
import com.expensetracker.app.ui.theme.AccentBlueSoft
import com.expensetracker.app.ui.theme.AccentBlueText
import com.expensetracker.app.ui.theme.BlackCanvas
import com.expensetracker.app.ui.theme.BorderSubtle
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.DarkSurfaceElevated
import com.expensetracker.app.ui.theme.IncomeGreen
import com.expensetracker.app.ui.theme.TextMuted
import com.expensetracker.app.ui.theme.TextWhite
import com.expensetracker.core.model.Account
import com.expensetracker.core.model.BudgetProgress
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.DebtDirection
import com.expensetracker.core.model.RecurrenceInterval
import com.expensetracker.core.model.RecurringTransaction
import com.expensetracker.core.model.TransactionType
import com.expensetracker.core.validation.InputValidator
import com.expensetracker.core.validation.ValidationResult
import java.io.File
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val CURRENCY_OPTIONS = listOf("₹", "$", "€", "£", "¥")

@Composable
fun ProfilePage(
    state: MainUiState,
    menuScrollState: ScrollState,
    hasNotificationPermission: Boolean,
    isBiometricAvailable: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenSubPage: (ProfileSubPage) -> Unit,
    onSaveUserName: (String) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onPickProfileImage: () -> Unit,
    onRemoveProfileImage: () -> Unit,
    // Accounts management callbacks
    onAddAccount: (String, String) -> Unit,
    onEditAccount: (Long, String, String) -> Unit,
    onAddCreditCardAccount: (String, String, String, String, String, Long?) -> Unit,
    onEditCreditCardAccount: (Long, String, String, String, String, String, Long?) -> Unit,
    onSetDefaultAccount: (Long) -> Unit,
    onSetAccountActive: (Long, Boolean) -> Unit,
    onMoveAccount: (Long, Int) -> Unit,
    onDeleteAccount: (Long) -> Unit,
    onViewAccountDetails: (Account) -> Unit,
    onDismissAccountDetails: () -> Unit,
    // Debt management callbacks
    onAddDebtBorrowing: (String, String, LocalDate, LocalDate?, String?, DebtDirection, Long?, () -> Unit) -> Unit,
    onRecordDebtRepayment: (Long, Long, String, LocalDate, String?, () -> Unit) -> Unit,
    onDeleteDebtBorrowing: (Long) -> Unit,
    onClearDebtError: () -> Unit,
    // Recurring callbacks
    onAddRecurring: (String, TransactionType, String, RecurrenceInterval, Int, LocalDate, Long) -> Unit,
    onDeleteRecurring: (Long) -> Unit,
    // Categories callbacks
    onSelectCategoryTab: (TransactionType) -> Unit,
    onAddCategory: (String, TransactionType) -> Unit,
    onEditCategory: (Long, String) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    // Budgets callbacks
    onSaveMonthlyBudget: (String?, String) -> Unit,
    onDeleteBudget: (Long) -> Unit,
    // Security callbacks
    onVerifyCurrentPin: (String) -> Boolean,
    onSetSecurityPin: (String) -> Unit,
    onRemoveSecurityPin: () -> Unit,
    onRequestBiometricToggle: (Boolean) -> Unit,
    onDeleteAllAppData: () -> Unit,
    // Database callback
    onExportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (state.profileSubPage) {
        ProfileSubPage.MENU -> ProfileMainScreen(
            state = state,
            scrollState = menuScrollState,
            onOpenSubPage = onOpenSubPage,
            onSaveUserName = onSaveUserName,
            onPickProfileImage = onPickProfileImage,
            onRemoveProfileImage = onRemoveProfileImage,
            modifier = modifier
        )

        ProfileSubPage.ACCOUNTS -> ManageAccountsScreen(
            state = state,
            onAddAccount = onAddAccount,
            onEditAccount = onEditAccount,
            onAddCreditCardAccount = onAddCreditCardAccount,
            onEditCreditCardAccount = onEditCreditCardAccount,
            onSetDefaultAccount = onSetDefaultAccount,
            onSetAccountActive = onSetAccountActive,
            onMoveAccount = onMoveAccount,
            onDeleteAccount = onDeleteAccount,
            onViewAccountDetails = onViewAccountDetails,
            onDismissAccountDetails = onDismissAccountDetails,
            onOpenDebtManagement = { onOpenSubPage(ProfileSubPage.DEBT) },
            modifier = modifier
        )

        ProfileSubPage.DEBT -> DebtManagementScreen(
            state = state,
            onAddDebtEntry = onAddDebtBorrowing,
            onRecordRepayment = onRecordDebtRepayment,
            onDeleteBorrowing = onDeleteDebtBorrowing,
            onClearDebtError = onClearDebtError,
            modifier = modifier
        )

        ProfileSubPage.RECURRING -> RecurringTransactionsScreen(
            state = state,
            hasNotificationPermission = hasNotificationPermission,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onAddRecurring = onAddRecurring,
            onDeleteRecurring = onDeleteRecurring,
            modifier = modifier
        )

        ProfileSubPage.CATEGORIES -> CategoryManagementScreen(
            state = state,
            onSelectTab = onSelectCategoryTab,
            onAddCategory = onAddCategory,
            onEditCategory = onEditCategory,
            onDeleteCategory = onDeleteCategory,
            modifier = modifier
        )

        ProfileSubPage.BUDGETS -> BudgetManagementScreen(
            state = state,
            hasNotificationPermission = hasNotificationPermission,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onSaveBudget = onSaveMonthlyBudget,
            onDeleteBudget = onDeleteBudget,
            modifier = modifier
        )

        ProfileSubPage.SECURITY -> SecurityScreen(
            state = state,
            isBiometricAvailable = isBiometricAvailable,
            onCurrencyChanged = onCurrencyChanged,
            onVerifyCurrentPin = onVerifyCurrentPin,
            onSetSecurityPin = onSetSecurityPin,
            onRemoveSecurityPin = onRemoveSecurityPin,
            onRequestBiometricToggle = onRequestBiometricToggle,
            onDeleteAllAppData = onDeleteAllAppData,
            modifier = modifier
        )

        ProfileSubPage.DATABASE -> LocalDatabaseSettingsScreen(
            state = state,
            onExportBackup = onExportBackup,
            modifier = modifier
        )
    }
}

@Composable
private fun ProfileMainScreen(
    state: MainUiState,
    scrollState: ScrollState,
    onOpenSubPage: (ProfileSubPage) -> Unit,
    onSaveUserName: (String) -> Unit,
    onPickProfileImage: () -> Unit,
    onRemoveProfileImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val avatarBitmap: ImageBitmap? = remember(state.profileImageDraft) {
        loadAvatarBitmap(state.profileImageDraft)
    }

    var showEditNameDialog by remember { mutableStateOf(false) }
    var nameDialogInput by remember { mutableStateOf(state.userSettings.userName) }
    var showPhotoOptionsDialog by remember { mutableStateOf(false) }

    val linkEntries = listOf(
        Triple("Manage Accounts", Icons.Rounded.AccountBalance, ProfileSubPage.ACCOUNTS),
        Triple("Debt Management", Icons.Rounded.Payments, ProfileSubPage.DEBT),
        Triple("Recurring Transactions", Icons.Rounded.Repeat, ProfileSubPage.RECURRING),
        Triple("Category Management", Icons.Rounded.Category, ProfileSubPage.CATEGORIES),
        Triple("Budget Management", Icons.Rounded.AccountBalanceWallet, ProfileSubPage.BUDGETS),
        Triple("Security", Icons.Rounded.Lock, ProfileSubPage.SECURITY),
        Triple("Local Database & Backup", Icons.Rounded.Storage, ProfileSubPage.DATABASE)
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Profile Header: circular icon on the left, name + pen edit icon on the right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clickable { showPhotoOptionsDialog = true },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(DarkSurfaceElevated)
                        .border(1.dp, BorderSubtle, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap,
                            contentDescription = "Profile image",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = "Profile photo",
                            modifier = Modifier.size(34.dp),
                            tint = TextMuted
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(AccentBlue)
                        .border(1.dp, BlackCanvas, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit profile photo",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.userSettings.userName.ifBlank { "Set your name" },
                    style = MaterialTheme.typography.titleLarge,
                    color = if (state.userSettings.userName.isBlank()) TextMuted else TextWhite,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = {
                    nameDialogInput = state.userSettings.userName
                    showEditNameDialog = true
                },
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit name",
                    tint = AccentBlueText
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Borderless navigation table with icons for remaining pages
        linkEntries.forEach { (label, icon, subPage) ->
            ProfileLinkRow(
                title = label,
                icon = icon,
                onClick = { onOpenSubPage(subPage) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }

    if (showEditNameDialog) {
        val focusManager = LocalFocusManager.current
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = DarkCardSurface,
            title = {
                Text("Edit Name", style = MaterialTheme.typography.titleLarge, color = TextWhite)
            },
            text = {
                OutlinedTextField(
                    value = nameDialogInput,
                    onValueChange = { nameDialogInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Name", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("Your name", style = MaterialTheme.typography.bodyLarge) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onSaveUserName(nameDialogInput)
                            showEditNameDialog = false
                        }
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onSaveUserName(nameDialogInput)
                        showEditNameDialog = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) {
                    Text("Save", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditNameDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        )
    }

    if (showPhotoOptionsDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoOptionsDialog = false },
            containerColor = DarkCardSurface,
            title = {
                Text("Profile Photo", style = MaterialTheme.typography.titleLarge, color = TextWhite)
            },
            text = {
                Text(
                    text = if (avatarBitmap != null) {
                        "Choose a new photo or remove your current profile picture."
                    } else {
                        "Choose a profile picture from your device."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPhotoOptionsDialog = false
                        onPickProfileImage()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) {
                    Text(
                        text = if (avatarBitmap != null) "Change Photo" else "Choose Photo",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (avatarBitmap != null) {
                        TextButton(
                            onClick = {
                                showPhotoOptionsDialog = false
                                onRemoveProfileImage()
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                        ) {
                            Text("Remove", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                        }
                    }
                    TextButton(
                        onClick = { showPhotoOptionsDialog = false },
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                    }
                }
            }
        )
    }
}

@Composable
private fun ProfileLinkRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Normal),
                color = TextWhite
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = TextMuted
        )
    }
}

@Composable
private fun ManageAccountsScreen(
    state: MainUiState,
    onAddAccount: (String, String) -> Unit,
    onEditAccount: (Long, String, String) -> Unit,
    onAddCreditCardAccount: (String, String, String, String, String, Long?) -> Unit,
    onEditCreditCardAccount: (Long, String, String, String, String, String, Long?) -> Unit,
    onSetDefaultAccount: (Long) -> Unit,
    onSetAccountActive: (Long, Boolean) -> Unit,
    onMoveAccount: (Long, Int) -> Unit,
    onDeleteAccount: (Long) -> Unit,
    onViewAccountDetails: (Account) -> Unit,
    onDismissAccountDetails: () -> Unit,
    onOpenDebtManagement: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val currency = state.userSettings.currencySymbol
    val activeRegularAccounts = state.activeRegularAccounts
    val activeFundingAccounts = state.activeFundingAccounts
    val inactiveRegularAccounts = state.inactiveRegularAccounts
    val debtAccount = state.debtAccount

    var showAddDialog by remember { mutableStateOf(false) }
    var addAsCreditCard by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }
    var shortNameInput by remember { mutableStateOf("") }
    var creditLimitInput by remember { mutableStateOf("") }
    var billingDayInput by remember { mutableStateOf("") }
    var settlementDayInput by remember { mutableStateOf("") }
    var plannedAccountIdInput by remember { mutableStateOf<Long?>(null) }
    var addDialogError by remember { mutableStateOf<String?>(null) }

    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var editNameDraft by remember { mutableStateOf("") }
    var editShortDraft by remember { mutableStateOf("") }
    var editLimitDraft by remember { mutableStateOf("") }
    var editBillingDayDraft by remember { mutableStateOf("") }
    var editSettlementDayDraft by remember { mutableStateOf("") }
    var editPlannedAccountIdDraft by remember { mutableStateOf<Long?>(null) }
    var editDialogError by remember { mutableStateOf<String?>(null) }

    var pendingDeactivateAccount by remember { mutableStateOf<Account?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        AnimatedVisibility(visible = state.accountError != null && !showAddDialog) {
            Text(
                text = state.accountError.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = AccentBlueText
            )
        }

        // Section 1: Active Accounts (regular wallets + permanent built-in Debt Account)
        Text(
            text = "Active Accounts",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
            color = TextWhite
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            activeRegularAccounts.forEachIndexed { index, account ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onViewAccountDetails(account) }
                        ) {
                            Text(
                                text = "${account.serialNumber}.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextMuted
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = account.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TextWhite
                                    )
                                    Text(
                                        text = account.shortName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted
                                    )
                                    if (account.isCreditCard) {
                                        Text(
                                            text = "Card",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = AccentBlueText
                                        )
                                    }
                                }
                                val accountSummaryLine = if (account.isCreditCard) {
                                    val limitText = formatCurrency(account.creditLimit ?: BigDecimal.ZERO, currency)
                                    val planSuffix = account.plannedSettlementAccountId?.let { id ->
                                        activeFundingAccounts.firstOrNull { it.id == id }?.let { " · Plan ${it.shortName}" }
                                    }.orEmpty()
                                    "Used ${formatCurrency(account.balance, currency)} / $limitText · Bill ${account.billingDay ?: 1} · Due ${account.settlementDay ?: 1}$planSuffix"
                                } else {
                                    formatCurrency(account.balance, currency)
                                }
                                Text(
                                    text = accountSummaryLine,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            }
                        }

                        if (account.isDefault) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(AccentBlue)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Default",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White
                                )
                            }
                        } else {
                            TextButton(
                                onClick = { onSetDefaultAccount(account.id) },
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                            ) {
                                Text(
                                    text = "Set Default",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AccentBlueText
                                )
                            }
                        }
                    }

                    // Reorder / Details / Edit / Deactivate / Delete action row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(
                            onClick = { onMoveAccount(account.id, -1) },
                            enabled = index > 0,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Move wallet up",
                                tint = if (index > 0) TextWhite else TextMuted.copy(alpha = 0.3f)
                            )
                        }
                        IconButton(
                            onClick = { onMoveAccount(account.id, 1) },
                            enabled = index < activeRegularAccounts.lastIndex,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Move wallet down",
                                tint = if (index < activeRegularAccounts.lastIndex) TextWhite else TextMuted.copy(alpha = 0.3f)
                            )
                        }
                        IconButton(
                            onClick = { onViewAccountDetails(account) },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = "View account details",
                                tint = TextMuted
                            )
                        }
                        IconButton(
                            onClick = {
                                editingAccount = account
                                editNameDraft = account.name
                                editShortDraft = account.shortName
                                editLimitDraft = account.creditLimit?.stripTrailingZeros()?.toPlainString().orEmpty()
                                editBillingDayDraft = account.billingDay?.toString().orEmpty()
                                editSettlementDayDraft = account.settlementDay?.toString().orEmpty()
                                editPlannedAccountIdDraft = account.plannedSettlementAccountId
                                editDialogError = null
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit wallet",
                                tint = TextMuted
                            )
                        }
                        val canDeactivate = account.isCreditCard || activeFundingAccounts.size > 1
                        IconButton(
                            onClick = { pendingDeactivateAccount = account },
                            enabled = canDeactivate,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PauseCircleOutline,
                                contentDescription = "Deactivate account",
                                tint = if (canDeactivate) TextMuted else TextMuted.copy(alpha = 0.3f)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteAccount(account.id) },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete wallet",
                                tint = TextMuted
                            )
                        }
                    }
                }
            }

            // Built-in Debt Account (permanently active, cannot be deactivated or deleted)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDebtManagement),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyLarge,
                        color = AccentBlueText
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = debtAccount.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextWhite
                            )
                            Text(
                                text = debtAccount.shortName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                        Text(
                            text = "Outstanding ${formatCurrency(debtAccount.balance, currency)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                }

                TextButton(
                    onClick = onOpenDebtManagement,
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text(
                        text = "Manage",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AccentBlueText
                    )
                }
            }
        }

        // Button below active accounts opening dialog to add a new account
        Button(
            onClick = {
                addAsCreditCard = false
                nameInput = ""
                shortNameInput = ""
                creditLimitInput = ""
                billingDayInput = ""
                settlementDayInput = ""
                plannedAccountIdInput = activeFundingAccounts.firstOrNull()?.id
                addDialogError = null
                showAddDialog = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentBlue,
                contentColor = Color.White
            )
        ) {
            Text("Add New Account", style = MaterialTheme.typography.labelLarge)
        }

        // Section 2: Inactive Accounts
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Inactive Accounts",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
            color = TextWhite
        )

        if (inactiveRegularAccounts.isEmpty()) {
            Text(
                text = "No deactivated accounts",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                inactiveRegularAccounts.forEach { account ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onViewAccountDetails(account) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "${account.serialNumber}.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextMuted
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = account.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = TextWhite.copy(alpha = 0.78f)
                                        )
                                        Text(
                                            text = account.shortName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextMuted
                                        )
                                    }
                                    Text(
                                        text = if (account.isCreditCard) {
                                            "Card · Used ${formatCurrency(account.balance, currency)} · Inactive"
                                        } else {
                                            "${formatCurrency(account.balance, currency)} · Inactive"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted
                                    )
                                }
                            }

                            TextButton(
                                onClick = { onSetAccountActive(account.id, true) },
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayCircleOutline,
                                    contentDescription = null,
                                    tint = AccentBlueText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Reactivate",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AccentBlueText
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { onViewAccountDetails(account) },
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Details & History",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            }
                            IconButton(
                                onClick = { onDeleteAccount(account.id) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete wallet",
                                    tint = TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeactivateAccount?.let { target ->
        val hasNonZeroBalance = target.balance.compareTo(BigDecimal.ZERO) != 0
        AlertDialog(
            onDismissRequest = { pendingDeactivateAccount = null },
            containerColor = DarkCardSurface,
            title = {
                Text("Deactivate ${target.name}?", style = MaterialTheme.typography.titleLarge, color = TextWhite)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (hasNonZeroBalance) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF78350F).copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(20.dp)
                                )
                                val warningText = if (target.isCreditCard) {
                                    "Unsettled balance warning: this credit card still has ${formatCurrency(target.balance, currency)} due."
                                } else {
                                    "Non-zero balance warning: this account still has ${formatCurrency(target.balance, currency)}."
                                }
                                Text(
                                    text = warningText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextWhite
                                )
                            }
                        }
                    }
                    Text(
                        text = "Deactivating preserves this account's balance and transaction history, removes it from Home, Income, Expense, and Transfer forms, and pauses its recurring transactions until reactivated.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetAccountActive(target.id, false)
                        pendingDeactivateAccount = null
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) {
                    Text("Deactivate", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeactivateAccount = null },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        )
    }

    state.accountDetailsTarget?.let { detailsAcc ->
        AccountDetailsHistoryDialog(
            account = detailsAcc,
            currency = currency,
            transactions = state.accountDetailsTransactions,
            isLoading = state.isLoadingAccountDetails,
            onDismiss = onDismissAccountDetails,
            onToggleActive = {
                onSetAccountActive(detailsAcc.id, !detailsAcc.isActive)
            }
        )
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = DarkCardSurface,
            title = {
                Text(
                    text = if (addAsCreditCard) "Add Credit Card" else "Add Wallet / Account",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Wallet vs Credit Card selector
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = DarkSurfaceElevated,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(false to "Regular Wallet", true to "Credit Card").forEach { (isCard, label) ->
                                val selected = addAsCreditCard == isCard
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) AccentBlueSoft else Color.Transparent)
                                        .clickable {
                                            addAsCreditCard = isCard
                                            addDialogError = null
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) TextWhite else TextMuted
                                    )
                                }
                            }
                        }
                    }

                    AccountFormFields(
                        currency = currency,
                        isCreditCard = addAsCreditCard,
                        name = nameInput,
                        onNameChange = {
                            nameInput = it
                            addDialogError = null
                        },
                        shortName = shortNameInput,
                        onShortNameChange = {
                            if (it.length <= 8) shortNameInput = it.uppercase()
                            addDialogError = null
                        },
                        creditLimit = creditLimitInput,
                        onCreditLimitChange = {
                            creditLimitInput = MainViewModel.filterDecimalInput(it)
                            addDialogError = null
                        },
                        billingDay = billingDayInput,
                        onBillingDayChange = {
                            billingDayInput = it.filter(Char::isDigit).take(2)
                            addDialogError = null
                        },
                        settlementDay = settlementDayInput,
                        onSettlementDayChange = {
                            settlementDayInput = it.filter(Char::isDigit).take(2)
                            addDialogError = null
                        },
                        plannedAccountId = plannedAccountIdInput,
                        onPlannedAccountIdChange = { plannedAccountIdInput = it },
                        fundingAccounts = activeFundingAccounts,
                        errorMessage = addDialogError ?: state.accountError
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        val err = validateAccountFormInputs(
                            name = nameInput,
                            shortName = shortNameInput,
                            isCreditCard = addAsCreditCard,
                            creditLimit = creditLimitInput,
                            billingDay = billingDayInput,
                            settlementDay = settlementDayInput
                        )
                        if (err != null) {
                            addDialogError = err
                        } else {
                            if (addAsCreditCard) {
                                onAddCreditCardAccount(
                                    nameInput,
                                    shortNameInput,
                                    creditLimitInput,
                                    billingDayInput,
                                    settlementDayInput,
                                    plannedAccountIdInput
                                )
                            } else {
                                onAddAccount(nameInput, shortNameInput)
                            }
                            showAddDialog = false
                        }
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) {
                    Text(
                        text = if (addAsCreditCard) "Add Card" else "Add Account",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        )
    }

    editingAccount?.let { target ->
        AlertDialog(
            onDismissRequest = { editingAccount = null },
            containerColor = DarkCardSurface,
            title = {
                Text(
                    text = if (target.isCreditCard) "Edit Card #${target.serialNumber}" else "Edit Wallet #${target.serialNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AccountFormFields(
                        currency = currency,
                        isCreditCard = target.isCreditCard,
                        name = editNameDraft,
                        onNameChange = {
                            editNameDraft = it
                            editDialogError = null
                        },
                        shortName = editShortDraft,
                        onShortNameChange = {
                            if (it.length <= 8) editShortDraft = it.uppercase()
                            editDialogError = null
                        },
                        creditLimit = editLimitDraft,
                        onCreditLimitChange = {
                            editLimitDraft = MainViewModel.filterDecimalInput(it)
                            editDialogError = null
                        },
                        billingDay = editBillingDayDraft,
                        onBillingDayChange = {
                            editBillingDayDraft = it.filter(Char::isDigit).take(2)
                            editDialogError = null
                        },
                        settlementDay = editSettlementDayDraft,
                        onSettlementDayChange = {
                            editSettlementDayDraft = it.filter(Char::isDigit).take(2)
                            editDialogError = null
                        },
                        plannedAccountId = editPlannedAccountIdDraft,
                        onPlannedAccountIdChange = { editPlannedAccountIdDraft = it },
                        fundingAccounts = activeFundingAccounts,
                        errorMessage = editDialogError ?: state.accountError
                    )
                }
            },
            confirmButton = {
                TextButton(
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    onClick = {
                        focusManager.clearFocus()
                        val err = validateAccountFormInputs(
                            name = editNameDraft,
                            shortName = editShortDraft,
                            isCreditCard = target.isCreditCard,
                            creditLimit = editLimitDraft,
                            billingDay = editBillingDayDraft,
                            settlementDay = editSettlementDayDraft
                        )
                        if (err != null) {
                            editDialogError = err
                        } else {
                            if (target.isCreditCard) {
                                onEditCreditCardAccount(
                                    target.id,
                                    editNameDraft,
                                    editShortDraft,
                                    editLimitDraft,
                                    editBillingDayDraft,
                                    editSettlementDayDraft,
                                    editPlannedAccountIdDraft
                                )
                            } else {
                                onEditAccount(target.id, editNameDraft, editShortDraft)
                            }
                            editingAccount = null
                        }
                    }
                ) {
                    Text("Save", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    onClick = { editingAccount = null }
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        )
    }
}

private fun validateAccountFormInputs(
    name: String,
    shortName: String,
    isCreditCard: Boolean,
    creditLimit: String,
    billingDay: String,
    settlementDay: String
): String? {
    val nameResult = InputValidator.validateAccountName(name)
    if (nameResult is ValidationResult.Invalid) return nameResult.errorMessage
    val cleanName = (nameResult as ValidationResult.Valid).value
    val shortResult = InputValidator.normalizeAccountShortName(shortName, cleanName)
    if (shortResult is ValidationResult.Invalid) return shortResult.errorMessage
    if (!isCreditCard) return null
    val limitResult = InputValidator.validateAmount(creditLimit)
    if (limitResult is ValidationResult.Invalid) {
        return limitResult.errorMessage.replace("Amount", "Credit limit")
    }
    val billingResult = InputValidator.validateDayOfMonth(billingDay, "Billing date")
    if (billingResult is ValidationResult.Invalid) return billingResult.errorMessage
    val settlementResult = InputValidator.validateDayOfMonth(settlementDay, "Last settlement date")
    if (settlementResult is ValidationResult.Invalid) return settlementResult.errorMessage
    return null
}

@Composable
private fun AccountFormFields(
    currency: String,
    isCreditCard: Boolean,
    name: String,
    onNameChange: (String) -> Unit,
    shortName: String,
    onShortNameChange: (String) -> Unit,
    creditLimit: String,
    onCreditLimitChange: (String) -> Unit,
    billingDay: String,
    onBillingDayChange: (String) -> Unit,
    settlementDay: String,
    onSettlementDayChange: (String) -> Unit,
    plannedAccountId: Long?,
    onPlannedAccountIdChange: (Long?) -> Unit,
    fundingAccounts: List<Account>,
    errorMessage: String?
) {
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(if (isCreditCard) "Card Name" else "Wallet Name", style = MaterialTheme.typography.bodyMedium) },
        placeholder = { Text(if (isCreditCard) "e.g. HDFC Regalia" else "e.g. Savings Bank, Cash", style = MaterialTheme.typography.bodyLarge) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Next
        ),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AccentBlue,
            unfocusedBorderColor = BorderSubtle
        )
    )

    OutlinedTextField(
        value = shortName,
        onValueChange = onShortNameChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Short Name / Acronym (optional)", style = MaterialTheme.typography.bodyMedium) },
        placeholder = { Text(if (isCreditCard) "e.g. REG" else "e.g. SB, CASH", style = MaterialTheme.typography.bodyLarge) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            imeAction = if (isCreditCard) ImeAction.Next else ImeAction.Done
        ),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AccentBlue,
            unfocusedBorderColor = BorderSubtle
        )
    )

    if (isCreditCard) {
        OutlinedTextField(
            value = creditLimit,
            onValueChange = onCreditLimitChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Credit Limit ($currency)", style = MaterialTheme.typography.bodyMedium) },
            placeholder = { Text("e.g. 50000", style = MaterialTheme.typography.bodyLarge) },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentBlue,
                unfocusedBorderColor = BorderSubtle
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = billingDay,
                onValueChange = onBillingDayChange,
                modifier = Modifier.weight(1f),
                label = { Text("Billing Day", style = MaterialTheme.typography.bodyMedium) },
                placeholder = { Text("1-31", style = MaterialTheme.typography.bodyLarge) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentBlue,
                    unfocusedBorderColor = BorderSubtle
                )
            )

            OutlinedTextField(
                value = settlementDay,
                onValueChange = onSettlementDayChange,
                modifier = Modifier.weight(1f),
                label = { Text("Due Day", style = MaterialTheme.typography.bodyMedium) },
                placeholder = { Text("1-31", style = MaterialTheme.typography.bodyLarge) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentBlue,
                    unfocusedBorderColor = BorderSubtle
                )
            )
        }

        if (fundingAccounts.isNotEmpty()) {
            Text(
                text = "Planned Settlement Account (optional)",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = plannedAccountId == null,
                    onClick = { onPlannedAccountIdChange(null) },
                    label = { Text("None", style = MaterialTheme.typography.bodyMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentBlueSoft,
                        selectedLabelColor = TextWhite
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = plannedAccountId == null,
                        borderColor = BorderSubtle,
                        selectedBorderColor = AccentBlue
                    )
                )
                fundingAccounts.forEach { wallet ->
                    val selected = plannedAccountId == wallet.id
                    FilterChip(
                        selected = selected,
                        onClick = { onPlannedAccountIdChange(wallet.id) },
                        label = { Text("#${wallet.serialNumber} ${wallet.shortName}", style = MaterialTheme.typography.bodyMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentBlueSoft,
                            selectedLabelColor = TextWhite
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = BorderSubtle,
                            selectedBorderColor = AccentBlue
                        )
                    )
                }
            }
        }
    }

    if (!errorMessage.isNullOrBlank()) {
        Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun AccountDetailsHistoryDialog(
    account: Account,
    currency: String,
    transactions: List<com.expensetracker.core.model.Transaction>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onToggleActive: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkCardSurface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#${account.serialNumber} ${account.name} (${account.shortName})",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val balanceSubtitle = if (account.isCreditCard) {
                        "Used ${formatCurrency(account.balance, currency)} / ${formatCurrency(account.creditLimit ?: BigDecimal.ZERO, currency)} · ${if (account.isActive) "Active" else "Inactive"}"
                    } else {
                        "${formatCurrency(account.balance, currency)} · ${if (account.isActive) "Active" else "Inactive"}"
                    }
                    Text(
                        text = balanceSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (account.isActive) AccentBlueText else TextMuted
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Account History (${transactions.size})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
                if (isLoading) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AccentBlue)
                    }
                } else if (transactions.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No transactions recorded for this account",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        transactions.forEach { tx ->
                            val txTitle = when (tx.type) {
                                TransactionType.TRANSFER -> {
                                    if (tx.accountId == account.id) {
                                        "Transfer Out -> ${tx.targetAccountShortName ?: "?"}"
                                    } else {
                                        "Transfer In <- ${tx.accountShortName}"
                                    }
                                }
                                TransactionType.CREDIT_CARD_SETTLEMENT -> {
                                    if (tx.targetAccountId == account.id) {
                                        "Bill Paid <- ${tx.accountShortName}"
                                    } else {
                                        "Card Bill -> ${tx.targetAccountShortName ?: "?"}"
                                    }
                                }
                                TransactionType.DEBT_REPAYMENT,
                                TransactionType.DEBT_LENDING,
                                TransactionType.DEBT_COLLECTION,
                                TransactionType.DEBT_BORROWING -> tx.tagOrSource ?: "Debt"
                                else -> tx.tagOrSource?.takeIf { it.isNotBlank() } ?: "Unknown"
                            }
                            val txAmount = when (tx.type) {
                                TransactionType.INCOME,
                                TransactionType.DEBT_COLLECTION,
                                TransactionType.DEBT_BORROWING ->
                                    "+${formatCurrency(tx.amount, currency)}"
                                TransactionType.EXPENSE -> formatCurrency(tx.amount, currency)
                                TransactionType.DEBT_REPAYMENT,
                                TransactionType.DEBT_LENDING,
                                TransactionType.CREDIT_CARD_SETTLEMENT ->
                                    "-${formatCurrency(tx.amount, currency)}"
                                TransactionType.TRANSFER -> if (tx.accountId == account.id) {
                                    "-${formatCurrency(tx.amount, currency)}"
                                } else {
                                    "+${formatCurrency(tx.amount, currency)}"
                                }
                            }
                            val amountColor = when {
                                tx.type == TransactionType.INCOME -> IncomeGreen
                                tx.type == TransactionType.TRANSFER && tx.accountId != account.id -> IncomeGreen
                                tx.type == TransactionType.CREDIT_CARD_SETTLEMENT && tx.targetAccountId == account.id -> IncomeGreen
                                tx.type == TransactionType.CREDIT_CARD_SETTLEMENT ||
                                    tx.type == TransactionType.DEBT_REPAYMENT ||
                                    tx.type == TransactionType.DEBT_LENDING ||
                                    tx.type == TransactionType.DEBT_COLLECTION ||
                                    tx.type == TransactionType.DEBT_BORROWING -> AccentBlueText
                                else -> TextWhite
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = txTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatExpandedDate(tx.createdAt),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = txAmount,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = amountColor
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text("Close", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
            }
        },
        dismissButton = if (!account.isActive && !account.isDebt) {
            {
                TextButton(
                    onClick = onToggleActive,
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Reactivate", style = MaterialTheme.typography.labelLarge, color = IncomeGreen)
                }
            }
        } else {
            null
        }
    )
}

private enum class PinModalMode {
    SET_FIRST,
    SET_CONFIRM,
    VERIFY_TO_REMOVE
}

@Composable
private fun SecurityScreen(
    state: MainUiState,
    isBiometricAvailable: Boolean,
    onCurrencyChanged: (String) -> Unit,
    onVerifyCurrentPin: (String) -> Boolean,
    onSetSecurityPin: (String) -> Unit,
    onRemoveSecurityPin: () -> Unit,
    onRequestBiometricToggle: (Boolean) -> Unit,
    onDeleteAllAppData: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pinModalMode by remember { mutableStateOf<PinModalMode?>(null) }
    var firstPinEntered by remember { mutableStateOf("") }
    var pinModalError by remember { mutableStateOf<String?>(null) }

    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var deleteConfirmationInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Currency Selector Card (moved from Profile to Security)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, BorderSubtle),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Currency",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CURRENCY_OPTIONS.forEach { symbol ->
                        val selected = state.userSettings.currencySymbol == symbol
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onCurrencyChanged(symbol) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) AccentBlueSoft else Color.Transparent,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) AccentBlue else BorderSubtle
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = symbol,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    color = if (selected) TextWhite else TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        // PIN Lock Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, BorderSubtle),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "PIN Lock",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )
                Text(
                    text = if (state.isPinEnabled) {
                        "A 4-digit PIN is required when opening the app."
                    } else {
                        "Set a 4-digit PIN to lock your financial data."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            firstPinEntered = ""
                            pinModalError = null
                            pinModalMode = PinModalMode.SET_FIRST
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentBlue,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = if (state.isPinEnabled) "Change PIN" else "Set PIN",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (state.isPinEnabled) {
                        TextButton(
                            onClick = {
                                pinModalError = null
                                pinModalMode = PinModalMode.VERIFY_TO_REMOVE
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(
                                text = "Remove PIN",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        }

        // Fingerprint Unlock Card
        val canToggleFingerprint = state.isPinEnabled && (isBiometricAvailable || state.isBiometricEnabled)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (state.isPinEnabled) 1f else 0.65f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, BorderSubtle),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Fingerprint Unlock",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextWhite
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            !state.isPinEnabled -> "Set a 4-digit PIN first to enable fingerprint unlock"
                            isBiometricAvailable -> "Use your device fingerprint sensor to unlock the app"
                            else -> "No biometric/fingerprint hardware enrolled on this device"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = state.isBiometricEnabled && state.isPinEnabled,
                    onCheckedChange = onRequestBiometricToggle,
                    enabled = canToggleFingerprint,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = AccentBlue,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = DarkSurfaceElevated,
                        disabledUncheckedThumbColor = TextMuted.copy(alpha = 0.5f),
                        disabledUncheckedTrackColor = DarkSurfaceElevated.copy(alpha = 0.5f)
                    )
                )
            }
        }

        // Delete All App Data Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, BorderSubtle),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Delete All App Data",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )
                Text(
                    text = "Permanently deletes all transactions, wallets, categories, budgets, recurring rules, profile info, and security lock settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
                HoldToConfirmDeleteButton(
                    onConfirmed = {
                        deleteConfirmationInput = ""
                        showDeleteAllDialog = true
                    }
                )
            }
        }
    }

    // Custom Borderless PIN Setup / Removal Dialog
    pinModalMode?.let { mode ->
        Dialog(
            onDismissRequest = { pinModalMode = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BlackCanvas)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                val (title, subtitle) = when (mode) {
                    PinModalMode.SET_FIRST -> "Create 4-digit PIN" to "Enter a new PIN to secure the app"
                    PinModalMode.SET_CONFIRM -> "Confirm PIN" to "Re-enter your 4-digit PIN"
                    PinModalMode.VERIFY_TO_REMOVE -> "Verify PIN" to "Enter your current PIN to remove it"
                }

                BorderlessPinPad(
                    title = title,
                    subtitle = subtitle,
                    errorMessage = pinModalError,
                    onInputChanged = { pinModalError = null },
                    onPinComplete = { entered ->
                        when (mode) {
                            PinModalMode.SET_FIRST -> {
                                firstPinEntered = entered
                                pinModalError = null
                                pinModalMode = PinModalMode.SET_CONFIRM
                            }

                            PinModalMode.SET_CONFIRM -> {
                                if (entered == firstPinEntered) {
                                    onSetSecurityPin(entered)
                                    pinModalMode = null
                                } else {
                                    pinModalError = "PINs did not match. Try again."
                                    firstPinEntered = ""
                                    pinModalMode = PinModalMode.SET_FIRST
                                }
                            }

                            PinModalMode.VERIFY_TO_REMOVE -> {
                                if (onVerifyCurrentPin(entered)) {
                                    onRemoveSecurityPin()
                                    pinModalMode = null
                                } else {
                                    pinModalError = "Incorrect PIN"
                                }
                            }
                        }
                    },
                    onCancel = { pinModalMode = null }
                )
            }
        }
    }

    if (showDeleteAllDialog) {
        val canConfirm = deleteConfirmationInput.trim() == "DELETE"
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            containerColor = DarkCardSurface,
            title = {
                Text("Erase Everything?", style = MaterialTheme.typography.titleLarge, color = TextWhite)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "This action cannot be undone. Every transaction, wallet, category, budget, recurring schedule, profile photo, and PIN/biometric lock will be permanently deleted.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                    OutlinedTextField(
                        value = deleteConfirmationInput,
                        onValueChange = { deleteConfirmationInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Type DELETE to confirm", style = MaterialTheme.typography.bodyMedium) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFEF4444),
                            unfocusedBorderColor = BorderSubtle
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAllDialog = false
                        onDeleteAllAppData()
                    },
                    enabled = canConfirm,
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFB91C1C),
                        contentColor = Color.White
                    )
                ) {
                    Text("Delete Everything", style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteAllDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        )
    }
}

@Composable
private fun HoldToConfirmDeleteButton(
    onConfirmed: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var isHolding by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(isHolding) {
        if (isHolding) {
            progress.snapTo(0f)
            val result = progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1000, easing = LinearEasing)
            )
            if (result.endReason == AnimationEndReason.Finished) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                isHolding = false
                progress.snapTo(0f)
                onConfirmed()
            }
        } else if (progress.value > 0f) {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 160, easing = LinearEasing)
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF7F1D1D))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isHolding = true
                        tryAwaitRelease()
                        isHolding = false
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                .background(Color(0xFFEF4444))
        )
        Text(
            text = if (isHolding) "Hold to Confirm..." else "Hold to Delete All Data",
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringTransactionsScreen(
    state: MainUiState,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onAddRecurring: (String, TransactionType, String, RecurrenceInterval, Int, LocalDate, Long) -> Unit,
    onDeleteRecurring: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val currency = state.userSettings.currencySymbol

    var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
    val accounts = if (selectedType == TransactionType.INCOME) {
        state.activeFundingAccounts
    } else {
        state.activeRegularAccounts.ifEmpty { listOf(state.activeAccount) }
    }
    var selectedAccountId by remember(state.activeAccount.id) { mutableLongStateOf(state.activeAccount.id) }
    LaunchedEffect(selectedType, accounts) {
        if (accounts.isNotEmpty() && accounts.none { it.id == selectedAccountId }) {
            selectedAccountId = accounts.first().id
        }
    }
    var titleInput by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var selectedInterval by remember { mutableStateOf(RecurrenceInterval.MONTHLY) }
    var intervalCount by remember { mutableIntStateOf(1) }
    var startDate by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!hasNotificationPermission) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                border = BorderStroke(1.dp, BorderSubtle),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Allow notifications for day-before recurring reminders",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextWhite,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("Allow", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, BorderSubtle),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Add Recurring Transaction",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )

                // Expense / Income switch
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            TransactionType.EXPENSE to "Expense",
                            TransactionType.INCOME to "Income"
                        ).forEach { (type, label) ->
                            val isSelected = selectedType == type
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) AccentBlueSoft else Color.Transparent)
                                    .clickable { selectedType = type },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) TextWhite else TextMuted
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Title", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = {
                        Text(
                            text = if (selectedType == TransactionType.EXPENSE) "Rent, Netflix" else "Salary, Retainer",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        focusedLabelColor = AccentBlueText,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = MainViewModel.filterDecimalInput(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Amount ($currency)", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("0.00", style = MaterialTheme.typography.bodyLarge) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { focusManager.clearFocus() }
                    ),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        focusedLabelColor = AccentBlueText,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                Text(
                    text = "Repeat Pattern",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RecurrenceInterval.entries.forEach { interval ->
                        val isSelected = selectedInterval == interval
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedInterval = interval },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) AccentBlueSoft else Color.Transparent,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) AccentBlue else BorderSubtle
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = interval.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isSelected) TextWhite else TextMuted
                                )
                            }
                        }
                    }
                }

                // Every [N] unit stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val unitName = if (intervalCount == 1) {
                        selectedInterval.unitSingular
                    } else {
                        selectedInterval.unitPlural
                    }
                    Text(
                        text = "Every $intervalCount $unitName",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextWhite
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = intervalCount > 1) {
                                    if (intervalCount > 1) intervalCount--
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = DarkSurfaceElevated,
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = "Decrease interval",
                                    tint = if (intervalCount > 1) TextWhite else TextMuted
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = intervalCount < 99) {
                                    if (intervalCount < 99) intervalCount++
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = DarkSurfaceElevated,
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Increase interval",
                                    tint = TextWhite
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Wallet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accounts.forEach { acc ->
                        val isSelected = acc.id == selectedAccountId
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedAccountId = acc.id },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                            shape = RoundedCornerShape(12.dp),
                            label = {
                                Text(
                                    text = "#${acc.serialNumber} ${acc.shortName}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentBlueSoft,
                                selectedLabelColor = TextWhite
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = BorderSubtle,
                                selectedBorderColor = AccentBlue
                            )
                        )
                    }
                }

                // Occurrence Date Picker row
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    color = DarkSurfaceElevated,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Start Date: ${formatExpandedLocalDate(startDate)}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextWhite
                        )
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = "Select start date",
                            tint = AccentBlueText
                        )
                    }
                }

                AnimatedVisibility(visible = state.recurringError != null) {
                    Text(
                        text = state.recurringError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AccentBlueText
                    )
                }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onAddRecurring(
                            titleInput,
                            selectedType,
                            amountInput,
                            selectedInterval,
                            intervalCount,
                            startDate,
                            selectedAccountId
                        )
                        if (titleInput.isNotBlank() && amountInput.isNotBlank()) {
                            titleInput = ""
                            amountInput = ""
                            intervalCount = 1
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = Color.White
                    )
                ) {
                    Text("Add Recurring", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (state.recurringTransactions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Scheduled",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                color = TextWhite
            )
            state.recurringTransactions.forEach { rule ->
                RecurringRuleRow(
                    rule = rule,
                    currency = currency,
                    onDelete = { onDeleteRecurring(rule.id) }
                )
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            startDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Apply", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    onClick = { showDatePicker = false }
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun RecurringRuleRow(
    rule: RecurringTransaction,
    currency: String,
    onDelete: () -> Unit
) {
    val isIncome = rule.type == TransactionType.INCOME
    val formattedAmount = if (isIncome) {
        "+${formatCurrency(rule.amount, currency)}"
    } else {
        formatCurrency(rule.amount, currency)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rule.title,
                style = MaterialTheme.typography.bodyLarge,
                color = TextWhite
            )
            Spacer(modifier = Modifier.height(2.dp))
            val statusSuffix = if (!rule.isActive) " · Paused" else ""
            Text(
                text = "#${rule.accountSerialNumber} ${rule.accountShortName} · ${rule.patternLabel} · Next: ${formatExpandedLocalDate(rule.nextDueDate)}$statusSuffix",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = formattedAmount,
            style = MaterialTheme.typography.labelLarge,
            color = if (isIncome) IncomeGreen else TextWhite
        )

        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete recurring transaction",
                tint = TextMuted
            )
        }
    }
}

private fun loadAvatarBitmap(path: String): ImageBitmap? {
    if (path.isBlank()) return null
    val file = File(path)
    if (!file.exists()) return null
    return runCatching {
        BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
    }.getOrNull()
}

@Composable
private fun CategoryManagementScreen(
    state: MainUiState,
    onSelectTab: (TransactionType) -> Unit,
    onAddCategory: (String, TransactionType) -> Unit,
    onEditCategory: (Long, String) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var newCategoryInput by remember { mutableStateOf("") }
    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var editDraft by remember { mutableStateOf("") }

    val activeList = if (state.categoryManagementTab == TransactionType.EXPENSE) {
        state.expenseCategories
    } else {
        state.incomeCategories
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = DarkCardSurface,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    TransactionType.EXPENSE to "Expense",
                    TransactionType.INCOME to "Income"
                ).forEach { (type, label) ->
                    val selected = state.categoryManagementTab == type
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) AccentBlueSoft else Color.Transparent)
                            .clickable { onSelectTab(type) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) TextWhite else TextMuted
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newCategoryInput,
                onValueChange = { newCategoryInput = InputValidator.formatCategoryLiveInput(it) },
                modifier = Modifier.weight(1f),
                label = {
                    Text(
                        text = if (state.categoryManagementTab == TransactionType.EXPENSE) {
                            "New expense category"
                        } else {
                            "New income category"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        if (newCategoryInput.isNotBlank()) {
                            onAddCategory(newCategoryInput, state.categoryManagementTab)
                            newCategoryInput = ""
                        }
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentBlue,
                    unfocusedBorderColor = BorderSubtle
                )
            )

            Button(
                onClick = {
                    focusManager.clearFocus()
                    onAddCategory(newCategoryInput, state.categoryManagementTab)
                    if (newCategoryInput.isNotBlank()) newCategoryInput = ""
                },
                modifier = Modifier.defaultMinSize(minWidth = 52.dp, minHeight = 52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add category", tint = Color.White)
            }
        }

        AnimatedVisibility(visible = state.categoryError != null) {
            Text(
                text = state.categoryError.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = AccentBlueText
            )
        }

        if (activeList.isEmpty()) {
            Text(
                text = "No categories yet",
                style = MaterialTheme.typography.bodyLarge,
                color = TextMuted,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                activeList.forEachIndexed { index, category ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Normal),
                            color = TextWhite,
                            modifier = Modifier.weight(1f)
                        )
                        Row {
                            IconButton(
                                onClick = {
                                    editingCategory = category
                                    editDraft = category.name
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit category",
                                    tint = AccentBlueText
                                )
                            }
                            IconButton(
                                onClick = { onDeleteCategory(category.id) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete category",
                                    tint = TextMuted
                                )
                            }
                        }
                    }
                    if (index < activeList.lastIndex) {
                        HorizontalDivider(color = BorderSubtle, thickness = 1.dp)
                    }
                }
            }
        }
    }

    editingCategory?.let { target ->
        AlertDialog(
            onDismissRequest = { editingCategory = null },
            containerColor = DarkCardSurface,
            title = {
                Text("Edit Category", style = MaterialTheme.typography.titleLarge, color = TextWhite)
            },
            text = {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = { editDraft = InputValidator.formatCategoryLiveInput(it) },
                    singleLine = true,
                    label = { Text("Category Name", style = MaterialTheme.typography.bodyMedium) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                TextButton(
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    onClick = {
                        onEditCategory(target.id, editDraft)
                        editingCategory = null
                    }
                ) {
                    Text("Save", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    onClick = { editingCategory = null }
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = TextMuted)
                }
            }
        )
    }
}

@Composable
private fun BudgetManagementScreen(
    state: MainUiState,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onSaveBudget: (String?, String) -> Unit,
    onDeleteBudget: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val currency = state.userSettings.currencySymbol
    val existingOverall = state.budgets.firstOrNull { it.isOverall }

    var overallInput by remember(existingOverall?.monthlyLimit) {
        mutableStateOf(existingOverall?.monthlyLimit?.toPlainString().orEmpty())
    }
    var selectedCategoryName by remember { mutableStateOf("") }
    var categoryLimitInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!hasNotificationPermission) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                border = BorderStroke(1.dp, BorderSubtle),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Allow notifications for 80% & 100% budget alerts",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextWhite,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("Allow", style = MaterialTheme.typography.labelLarge, color = AccentBlueText)
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, BorderSubtle),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Monthly Overall Budget",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = overallInput,
                        onValueChange = { overallInput = MainViewModel.filterDecimalInput(it) },
                        modifier = Modifier.weight(1f),
                        label = { Text("Limit ($currency)", style = MaterialTheme.typography.bodyMedium) },
                        placeholder = { Text("20000", style = MaterialTheme.typography.bodyLarge) },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentBlue,
                            unfocusedBorderColor = BorderSubtle
                        )
                    )
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            onSaveBudget(null, overallInput)
                        },
                        modifier = Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) {
                        Text("Set", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, BorderSubtle),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Category Monthly Budget",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )

                if (state.expenseCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.expenseCategories.forEach { cat ->
                            val selected = selectedCategoryName.equals(cat.name, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { selectedCategoryName = cat.name },
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                                shape = RoundedCornerShape(12.dp),
                                label = { Text(cat.name, style = MaterialTheme.typography.bodyMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AccentBlueSoft,
                                    selectedLabelColor = TextWhite
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = BorderSubtle,
                                    selectedBorderColor = AccentBlue
                                )
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = selectedCategoryName,
                    onValueChange = { selectedCategoryName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Expense Category", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("Category name", style = MaterialTheme.typography.bodyLarge) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = categoryLimitInput,
                        onValueChange = { categoryLimitInput = MainViewModel.filterDecimalInput(it) },
                        modifier = Modifier.weight(1f),
                        label = { Text("Limit ($currency)", style = MaterialTheme.typography.bodyMedium) },
                        placeholder = { Text("5000", style = MaterialTheme.typography.bodyLarge) },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentBlue,
                            unfocusedBorderColor = BorderSubtle
                        )
                    )
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            if (selectedCategoryName.isNotBlank()) {
                                onSaveBudget(selectedCategoryName.trim(), categoryLimitInput)
                                categoryLimitInput = ""
                            }
                        },
                        enabled = selectedCategoryName.isNotBlank(),
                        modifier = Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) {
                        Text("Set", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }

                AnimatedVisibility(visible = state.budgetError != null) {
                    Text(
                        text = state.budgetError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AccentBlueText
                    )
                }
            }
        }

        if (state.budgetProgressList.isNotEmpty()) {
            Text(
                text = "Monthly Progress",
                style = MaterialTheme.typography.titleLarge,
                color = TextWhite
            )
            state.budgetProgressList.forEach { progress ->
                BudgetProgressCard(
                    progress = progress,
                    currency = currency,
                    onDelete = { onDeleteBudget(progress.budget.id) }
                )
            }
        }
    }
}

@Composable
private fun BudgetProgressCard(
    progress: BudgetProgress,
    currency: String,
    onDelete: () -> Unit
) {
    val label = progress.budget.categoryName ?: "Overall Monthly Budget"
    val pct = progress.percentageUsed
    val fraction = (pct / 100f).coerceIn(0f, 1f)
    val statusSuffix = if (pct >= 100f) " · Crossed" else ""

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = BorderStroke(1.dp, BorderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextWhite
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${formatCurrency(progress.spentAmount, currency)} / ${formatCurrency(progress.budget.monthlyLimit, currency)} (${String.format("%.1f", pct)}%$statusSuffix)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (pct >= 100f) AccentBlueText else TextMuted
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete budget",
                        tint = TextMuted
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(DarkSurfaceElevated)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(AccentBlue)
                )
            }
        }
    }
}

@Composable
private fun LocalDatabaseSettingsScreen(
    state: MainUiState,
    onExportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, BorderSubtle),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = state.databaseInfo.fileName,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )

                if (state.databaseInfo.filePath.isNotBlank()) {
                    Text(
                        text = state.databaseInfo.filePath,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }

                Text(
                    text = "Transactions: ${state.totalTransactionCount} · Backup: Downloads/expense-tracker",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onExportBackup,
                    enabled = !state.isExportingBackup,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = Color.White
                    )
                ) {
                    if (state.isExportingBackup) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Export Backup", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
