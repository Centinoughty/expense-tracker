package com.expensetracker.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.File
import com.expensetracker.app.BuildConfig
import com.expensetracker.app.ui.components.formatCurrency
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.state.MainViewModel
import com.expensetracker.app.ui.state.SettingsSubPage
import com.expensetracker.app.ui.theme.AccentBlue
import com.expensetracker.app.ui.theme.AccentBlueSoft
import com.expensetracker.app.ui.theme.AccentBlueText
import com.expensetracker.app.ui.theme.BorderSubtle
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.DarkSurfaceElevated
import com.expensetracker.app.ui.theme.TextMuted
import com.expensetracker.app.ui.theme.TextWhite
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
    onPickProfileImage: () -> Unit,
    onRemoveProfileImage: () -> Unit,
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
            onOpenSubPage = onOpenSubPage,
            modifier = modifier
        )

        SettingsSubPage.PROFILE -> ProfileSettingsScreen(
            state = state,
            onNameChanged = onNameChanged,
            onPhoneChanged = onPhoneChanged,
            onCurrencyChanged = onCurrencyChanged,
            onPickProfileImage = onPickProfileImage,
            onRemoveProfileImage = onRemoveProfileImage,
            onSaveProfile = onSaveProfile,
            modifier = modifier
        )

        SettingsSubPage.CATEGORIES -> CategoryManagementScreen(
            state = state,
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
            onSaveBudget = onSaveMonthlyBudget,
            onDeleteBudget = onDeleteBudget,
            modifier = modifier
        )

        SettingsSubPage.DATABASE -> LocalDatabaseSettingsScreen(
            state = state,
            onExportBackup = onExportBackup,
            modifier = modifier
        )
    }
}

@Composable
private fun SettingsHeadingsMenu(
    onOpenSubPage: (SettingsSubPage) -> Unit,
    modifier: Modifier = Modifier
) {
    val entries = listOf(
        Triple("Profile", Icons.Rounded.Person, SettingsSubPage.PROFILE),
        Triple("Category Management", Icons.Rounded.Category, SettingsSubPage.CATEGORIES),
        Triple("Budget Management", Icons.Rounded.AccountBalanceWallet, SettingsSubPage.BUDGETS),
        Triple("Local Database & Backup", Icons.Rounded.Storage, SettingsSubPage.DATABASE)
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp)
    ) {
        entries.forEach { (label, icon, subPage) ->
            SettingsTableRow(
                title = label,
                icon = icon,
                onClick = { onOpenSubPage(subPage) }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun SettingsTableRow(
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
private fun ProfileSettingsScreen(
    state: MainUiState,
    onNameChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onPickProfileImage: () -> Unit,
    onRemoveProfileImage: () -> Unit,
    onSaveProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val avatarBitmap: ImageBitmap? = remember(state.profileImageDraft) {
        loadAvatarBitmap(state.profileImageDraft)
    }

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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Profile photo upload & preview
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .clip(CircleShape)
                            .background(DarkSurfaceElevated)
                            .border(1.dp, BorderSubtle, CircleShape)
                            .clickable(onClick = onPickProfileImage),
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
                                contentDescription = "Upload profile image",
                                modifier = Modifier.size(36.dp),
                                tint = TextMuted
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onPickProfileImage,
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                        ) {
                            Text(
                                text = if (avatarBitmap != null) "Change Photo" else "Upload Photo",
                                style = MaterialTheme.typography.labelLarge,
                                color = AccentBlueText
                            )
                        }
                        if (avatarBitmap != null) {
                            TextButton(
                                onClick = onRemoveProfileImage,
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                            ) {
                                Text(
                                    text = "Remove",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = state.nameDraft,
                    onValueChange = onNameChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Name", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("Your name", style = MaterialTheme.typography.bodyLarge) },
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
                    value = state.phoneDraft,
                    onValueChange = onPhoneChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Phone Number", style = MaterialTheme.typography.bodyMedium) },
                    placeholder = { Text("Phone number", style = MaterialTheme.typography.bodyLarge) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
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
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        focusedLabelColor = AccentBlueText,
                        unfocusedBorderColor = BorderSubtle
                    )
                )

                Text(
                    text = "Currency",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CURRENCY_OPTIONS.forEach { symbol ->
                        val selected = state.currencyDraft == symbol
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

                AnimatedVisibility(visible = state.profileError != null) {
                    Text(
                        text = state.profileError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AccentBlueText
                    )
                }

                // Single primary action
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onSaveProfile()
                    },
                    enabled = !state.isSavingProfile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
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
                        Text("Save Profile", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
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
                listOf(TransactionType.EXPENSE to "Expense", TransactionType.INCOME to "Income").forEach { (type, label) ->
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
                onValueChange = { newCategoryInput = it },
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
                modifier = Modifier
                    .defaultMinSize(minWidth = 52.dp, minHeight = 52.dp),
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
                    onValueChange = { editDraft = it },
                    singleLine = true,
                    label = { Text("Category Name", style = MaterialTheme.typography.bodyMedium) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextWhite),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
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
                        text = "Allow notifications for budget alerts",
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

        // Monthly Overall Budget Card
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

        // Category Monthly Budget Card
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

                // Single primary action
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
