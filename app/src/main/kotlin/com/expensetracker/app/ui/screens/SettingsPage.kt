package com.expensetracker.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expensetracker.app.BuildConfig
import com.expensetracker.app.ui.components.LocalDatabaseBadge
import com.expensetracker.app.ui.components.formatCurrency
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.state.SettingsSubPage
import com.expensetracker.app.ui.theme.ActionBlue
import com.expensetracker.app.ui.theme.ActionBlueBright
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.DarkOutline
import com.expensetracker.app.ui.theme.DarkSurfaceElevated
import com.expensetracker.app.ui.theme.ExpenseCoral
import com.expensetracker.app.ui.theme.IncomeEmerald
import com.expensetracker.core.model.BudgetProgress
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.TransactionType

private val CURRENCY_OPTIONS = listOf("₹", "$", "€", "£", "¥")

@Composable
fun SettingsPage(
    state: MainUiState,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenSubPage: (SettingsSubPage) -> Unit,
    onNameChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onSelectCategoryTab: (TransactionType) -> Unit,
    onAddCategory: (String, TransactionType) -> Unit,
    onEditCategory: (Long, String) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onSaveMonthlyBudget: (String?, String) -> Unit,
    onDeleteBudget: (Long) -> Unit,
    onExportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (state.settingsSubPage) {
        SettingsSubPage.MENU -> SettingsHeadingsMenu(
            state = state,
            onOpenSubPage = onOpenSubPage,
            modifier = modifier
        )

        SettingsSubPage.PROFILE -> ProfileSettingsScreen(
            state = state,
            onBack = { onOpenSubPage(SettingsSubPage.MENU) },
            onNameChanged = onNameChanged,
            onPhoneChanged = onPhoneChanged,
            onCurrencyChanged = onCurrencyChanged,
            onSaveProfile = onSaveProfile,
            modifier = modifier
        )

        SettingsSubPage.CATEGORIES -> CategoryManagementScreen(
            state = state,
            onBack = { onOpenSubPage(SettingsSubPage.MENU) },
            onSelectTab = onSelectCategoryTab,
            onAddCategory = onAddCategory,
            onEditCategory = onEditCategory,
            onDeleteCategory = onDeleteCategory,
            modifier = modifier
        )

        SettingsSubPage.BUDGETS -> BudgetManagementScreen(
            state = state,
            hasNotificationPermission = hasNotificationPermission,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onBack = { onOpenSubPage(SettingsSubPage.MENU) },
            onSaveBudget = onSaveMonthlyBudget,
            onDeleteBudget = onDeleteBudget,
            modifier = modifier
        )

        SettingsSubPage.DATABASE -> LocalDatabaseSettingsScreen(
            state = state,
            onBack = { onOpenSubPage(SettingsSubPage.MENU) },
            onExportBackup = onExportBackup,
            modifier = modifier
        )
    }
}

@Composable
private fun SettingsHeadingsMenu(
    state: MainUiState,
    onOpenSubPage: (SettingsSubPage) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsHeadingRow(
            icon = Icons.Rounded.Person,
            title = "Profile",
            onClick = { onOpenSubPage(SettingsSubPage.PROFILE) }
        )

        SettingsHeadingRow(
            icon = Icons.Rounded.Category,
            title = "Category Management",
            onClick = { onOpenSubPage(SettingsSubPage.CATEGORIES) }
        )

        SettingsHeadingRow(
            icon = Icons.Rounded.AccountBalanceWallet,
            title = "Budget Management",
            onClick = { onOpenSubPage(SettingsSubPage.BUDGETS) }
        )

        SettingsHeadingRow(
            icon = Icons.Rounded.Storage,
            title = "Local Database & Backup",
            onClick = { onOpenSubPage(SettingsSubPage.DATABASE) }
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Expense Tracker v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun SettingsHeadingRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = BorderStroke(1.dp, DarkOutline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ActionBlueBright,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SubPageBackHeader(
    title: String,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back to Settings",
                tint = Color.White
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White
        )
    }
}

@Composable
private fun ProfileSettingsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onNameChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onSaveProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SubPageBackHeader(title = "Profile", onBack = onBack)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, DarkOutline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = state.nameDraft,
                    onValueChange = onNameChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Name") },
                    placeholder = { Text("Enter your name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ActionBlueBright,
                        focusedLabelColor = ActionBlueBright,
                        unfocusedBorderColor = DarkOutline
                    )
                )

                OutlinedTextField(
                    value = state.phoneDraft,
                    onValueChange = onPhoneChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Phone Number") },
                    placeholder = { Text("Enter phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onSaveProfile()
                        }
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ActionBlueBright,
                        focusedLabelColor = ActionBlueBright,
                        unfocusedBorderColor = DarkOutline
                    )
                )

                Text(
                    text = "Currency",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CURRENCY_OPTIONS.forEach { symbol ->
                        FilterChip(
                            selected = state.currencyDraft == symbol,
                            onClick = { onCurrencyChanged(symbol) },
                            label = { Text(symbol, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                AnimatedVisibility(visible = state.profileError != null) {
                    Text(
                        text = state.profileError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ExpenseCoral
                    )
                }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onSaveProfile()
                    },
                    enabled = !state.isSavingProfile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ActionBlue,
                        contentColor = Color.White
                    )
                ) {
                    if (state.isSavingProfile) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Save Profile", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryManagementScreen(
    state: MainUiState,
    onBack: () -> Unit,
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
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SubPageBackHeader(title = "Category Management", onBack = onBack)

        // Separate tabs for Expense and Income categories
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = DarkSurfaceElevated
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(TransactionType.EXPENSE to "Expense", TransactionType.INCOME to "Income").forEach { (type, label) ->
                    val selected = state.categoryManagementTab == type
                    val activeColor = if (type == TransactionType.EXPENSE) ExpenseCoral else IncomeEmerald
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) activeColor.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable { onSelectTab(type) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Add new category row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newCategoryInput,
                onValueChange = { newCategoryInput = it },
                modifier = Modifier.weight(1f),
                label = {
                    Text(
                        if (state.categoryManagementTab == TransactionType.EXPENSE) {
                            "New expense category"
                        } else {
                            "New income category"
                        }
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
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
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ActionBlueBright,
                    unfocusedBorderColor = DarkOutline
                )
            )

            Button(
                onClick = {
                    focusManager.clearFocus()
                    onAddCategory(newCategoryInput, state.categoryManagementTab)
                    if (newCategoryInput.isNotBlank()) newCategoryInput = ""
                },
                modifier = Modifier.height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add category", tint = Color.White)
            }
        }

        AnimatedVisibility(visible = state.categoryError != null) {
            Text(
                text = state.categoryError.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = ExpenseCoral
            )
        }

        if (activeList.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                border = BorderStroke(1.dp, DarkOutline)
            ) {
                Text(
                    text = "No categories yet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(18.dp)
                )
            }
        } else {
            activeList.forEach { category ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                    border = BorderStroke(1.dp, DarkOutline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        Row {
                            IconButton(
                                onClick = {
                                    editingCategory = category
                                    editDraft = category.name
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit category",
                                    tint = ActionBlueBright
                                )
                            }
                            IconButton(onClick = { onDeleteCategory(category.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete category",
                                    tint = ExpenseCoral
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingCategory?.let { target ->
        AlertDialog(
            onDismissRequest = { editingCategory = null },
            containerColor = DarkCardSurface,
            title = { Text("Edit Category", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = { editDraft = it },
                    singleLine = true,
                    label = { Text("Category Name") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEditCategory(target.id, editDraft)
                        editingCategory = null
                    }
                ) {
                    Text("Save", color = ActionBlueBright)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCategory = null }) {
                    Text("Cancel")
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
    onBack: () -> Unit,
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
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SubPageBackHeader(title = "Budget Management", onBack = onBack)

        if (!hasNotificationPermission) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2B2110)),
                border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Allow notifications for 50/75/90/100% alerts",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                    TextButton(onClick = onRequestNotificationPermission) {
                        Text("Allow", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Monthly Overall Budget Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, DarkOutline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Monthly Overall Budget",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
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
                        label = { Text("Limit ($currency)") },
                        placeholder = { Text("e.g., 20000") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ActionBlueBright,
                            unfocusedBorderColor = DarkOutline
                        )
                    )
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            onSaveBudget(null, overallInput)
                        },
                        modifier = Modifier.height(54.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                    ) {
                        Text("Set", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Category-wise Monthly Budget Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, DarkOutline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Category Monthly Budget",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )

                if (state.expenseCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.expenseCategories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategoryName.equals(cat.name, ignoreCase = true),
                                onClick = { selectedCategoryName = cat.name },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = selectedCategoryName,
                    onValueChange = { selectedCategoryName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Expense Category") },
                    placeholder = { Text("Pick above or type category") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ActionBlueBright,
                        unfocusedBorderColor = DarkOutline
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
                        label = { Text("Category Limit ($currency)") },
                        placeholder = { Text("e.g., 5000") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ActionBlueBright,
                            unfocusedBorderColor = DarkOutline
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
                        modifier = Modifier.height(54.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                    ) {
                        Text("Set", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }

                AnimatedVisibility(visible = state.budgetError != null) {
                    Text(
                        text = state.budgetError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ExpenseCoral
                    )
                }
            }
        }

        // Active Monthly Budgets & Live Progress
        if (state.budgetProgressList.isNotEmpty()) {
            Text(
                text = "This Month's Progress",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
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
    val barColor = when {
        pct >= 100f -> ExpenseCoral
        pct >= 90f -> Color(0xFFFB923C)
        pct >= 75f -> Color(0xFFFBBF24)
        pct >= 50f -> ActionBlueBright
        else -> IncomeEmerald
    }
    val fraction = (pct / 100f).coerceIn(0f, 1f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
        border = BorderStroke(1.dp, DarkOutline)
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
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "${formatCurrency(progress.spentAmount, currency)} / ${formatCurrency(progress.budget.monthlyLimit, currency)} (${String.format("%.1f", pct)}%)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = barColor
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete budget",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(DarkSurfaceElevated)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(barColor)
                )
            }
        }
    }
}

@Composable
private fun LocalDatabaseSettingsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onExportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SubPageBackHeader(title = "Local Database & Backup", onBack = onBack)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
            border = BorderStroke(1.dp, DarkOutline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SQLite Storage",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    LocalDatabaseBadge(databaseInfo = state.databaseInfo)
                }

                Text(
                    text = "File: ${state.databaseInfo.fileName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )

                if (state.databaseInfo.filePath.isNotBlank()) {
                    Text(
                        text = "Path: ${state.databaseInfo.filePath}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "Stored transactions: ${state.totalTransactionCount}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "Backup destination: Downloads/expense-tracker",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = onExportBackup,
                    enabled = !state.isExportingBackup,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ActionBlueBright.copy(alpha = 0.6f))
                ) {
                    if (state.isExportingBackup) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = ActionBlueBright,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = ActionBlueBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Export Backup",
                            color = ActionBlueBright,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
