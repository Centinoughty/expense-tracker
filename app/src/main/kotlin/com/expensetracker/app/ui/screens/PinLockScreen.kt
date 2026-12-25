package com.expensetracker.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.app.ui.theme.AccentBlue
import com.expensetracker.app.ui.theme.AccentBlueText
import com.expensetracker.app.ui.theme.BlackCanvas
import com.expensetracker.app.ui.theme.BorderSubtle
import com.expensetracker.app.ui.theme.PoppinsFontFamily
import com.expensetracker.app.ui.theme.TextMuted
import com.expensetracker.app.ui.theme.TextWhite

/**
 * Pure black app unlock screen supporting PIN (custom borderless keypad) and/or Fingerprint.
 */
@Composable
fun AppLockScreen(
    isPinEnabled: Boolean,
    isBiometricEnabled: Boolean,
    errorMessage: String?,
    onPinSubmitted: (String) -> Unit,
    onClearError: () -> Unit,
    onTriggerBiometric: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentTriggerBiometric by rememberUpdatedState(onTriggerBiometric)
    var promptedThisResume by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, isBiometricEnabled) {
        if (isBiometricEnabled &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            !promptedThisResume
        ) {
            promptedThisResume = true
            currentTriggerBiometric()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (isBiometricEnabled && !promptedThisResume) {
                        promptedThisResume = true
                        currentTriggerBiometric()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    promptedThisResume = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BlackCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isPinEnabled) {
            BorderlessPinPad(
                title = "Enter PIN",
                errorMessage = errorMessage,
                showBiometricKey = isBiometricEnabled,
                onBiometricClick = onTriggerBiometric,
                onInputChanged = onClearError,
                onPinComplete = onPinSubmitted,
                onCancel = null
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fingerprint,
                    contentDescription = "App Locked",
                    tint = AccentBlueText,
                    modifier = Modifier.size(64.dp)
                )
                Text(
                    text = "App Locked",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextWhite
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AccentBlueText,
                        textAlign = TextAlign.Center
                    )
                }
                Button(
                    onClick = onTriggerBiometric,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = Color.White
                    )
                ) {
                    Text("Unlock with Fingerprint", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/**
 * Custom borderless 4-digit PIN entry keypad containing only required digit keys (0-9) and backspace
 * (plus optional fingerprint trigger during app unlock), with zero boxes or borders.
 */
@Composable
fun BorderlessPinPad(
    title: String,
    subtitle: String? = null,
    errorMessage: String? = null,
    pinLength: Int = 4,
    showBiometricKey: Boolean = false,
    onBiometricClick: (() -> Unit)? = null,
    onInputChanged: () -> Unit = {},
    onPinComplete: (String) -> Unit,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var digits by remember(title) { mutableStateOf("") }

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank() && digits.length == pinLength) {
            digits = ""
        }
    }

    val digitStyle = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 26.sp,
        color = TextWhite
    )

    fun appendDigit(ch: Char) {
        if (digits.length >= pinLength) return
        onInputChanged()
        val updated = digits + ch
        digits = updated
        if (updated.length == pinLength) {
            onPinComplete(updated)
            digits = ""
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextWhite,
                textAlign = TextAlign.Center
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Minimal dot indicators
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pinLength) { idx ->
                val filled = idx < digits.length
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (filled) AccentBlue else BorderSubtle)
                )
            }
        }

        Box(
            modifier = Modifier.height(20.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AccentBlueText,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Borderless keypad with only necessary keys (1-9, 0, backspace)
        Column(
            modifier = Modifier.fillMaxWidth(0.84f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val rows = listOf(
                listOf('1', '2', '3'),
                listOf('4', '5', '6'),
                listOf('7', '8', '9')
            )
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEach { digit ->
                        BorderlessDigitKey(
                            digit = digit,
                            style = digitStyle,
                            onClick = { appendDigit(digit) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (showBiometricKey && onBiometricClick != null) {
                        IconButton(
                            onClick = onBiometricClick,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = "Unlock with fingerprint",
                                tint = AccentBlueText,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                BorderlessDigitKey(
                    digit = '0',
                    style = digitStyle,
                    onClick = { appendDigit('0') }
                )

                Box(
                    modifier = Modifier.size(64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = {
                            if (digits.isNotEmpty()) {
                                digits = digits.dropLast(1)
                            }
                        },
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = "Delete digit",
                            tint = TextWhite,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        if (onCancel != null) {
            TextButton(onClick = onCancel) {
                Text(
                    text = "Cancel",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun BorderlessDigitKey(
    digit: Char,
    style: TextStyle,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(64.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = digit.toString(),
            style = style
        )
    }
}
