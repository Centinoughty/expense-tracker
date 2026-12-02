package com.expensetracker.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.expensetracker.app.BuildConfig
import com.expensetracker.app.ui.components.LocalDatabaseBadge
import com.expensetracker.app.ui.state.MainUiState
import com.expensetracker.app.ui.theme.ActionBlue
import com.expensetracker.app.ui.theme.ActionBlueBright
import com.expensetracker.app.ui.theme.DarkCardSurface
import com.expensetracker.app.ui.theme.DarkOutline
import com.expensetracker.app.ui.theme.ExpenseCoral

private val CURRENCY_OPTIONS = listOf("₹", "$", "€", "£", "¥")

@Composable
fun SettingsPage(
    state: MainUiState,
    onNameChanged: (String) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onExportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Profile Settings: Name & Currency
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = ActionBlueBright
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = "Name & Currency",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                }

                OutlinedTextField(
                    value = state.nameDraft,
                    onValueChange = onNameChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Name") },
                    placeholder = { Text("Enter your name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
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
                        Text("Save", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Local Database & Backup Export to Downloads/expense-tracker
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = ActionBlueBright
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Local Database",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                    }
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

        Text(
            text = "Expense Tracker v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}
