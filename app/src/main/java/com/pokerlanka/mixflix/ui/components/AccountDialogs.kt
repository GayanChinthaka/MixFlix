package com.pokerlanka.mixflix.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.exceptions.NoCredentialException
import com.pokerlanka.mixflix.R
import com.pokerlanka.mixflix.core.account.MAX_NAME_LENGTH
import com.pokerlanka.mixflix.core.account.PIN_LENGTH
import com.pokerlanka.mixflix.core.account.SecretCheck
import com.pokerlanka.mixflix.core.sync.SignInCancelledException
import com.pokerlanka.mixflix.core.sync.SyncException
import com.pokerlanka.mixflix.core.util.AppLog
import com.pokerlanka.mixflix.ui.theme.AppBackground
import com.pokerlanka.mixflix.ui.theme.AppBorder
import com.pokerlanka.mixflix.ui.theme.AppSurface
import com.pokerlanka.mixflix.ui.theme.AppSurfaceVariant
import com.pokerlanka.mixflix.ui.theme.MoviepireRed
import com.pokerlanka.mixflix.ui.theme.TextMuted
import com.pokerlanka.mixflix.ui.theme.TextPrimary
import com.pokerlanka.mixflix.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** A message for the viewer, or null when there is nothing to say (they closed the chooser). */
fun Throwable.accountErrorMessage(context: Context): String? = when (this) {
    is SignInCancelledException -> null
    is NoCredentialException -> context.getString(R.string.sync_error_no_google_account)
    is SyncException -> context.getString(messageRes)
    else -> {
        AppLog.w("Account action failed", this)
        context.getString(R.string.account_error_generic)
    }
}

/** The message for a wrong or paused PIN check; null when it was right. */
fun SecretCheck.message(context: Context, wrongRes: Int): String? = when (this) {
    SecretCheck.Ok -> null
    SecretCheck.Wrong -> context.getString(wrongRes)
    is SecretCheck.Locked -> context.getString(R.string.account_too_many_tries, seconds)
}

/**
 * Four-digit PIN entry with an on-screen keypad, which a TV remote can move around, and
 * the number keys of a remote or keyboard. [onComplete] gets the four digits and returns
 * an error to show, or null when the PIN was accepted (the caller then closes the dialog).
 */
@Composable
fun PinPadDialog(
    title: String,
    isTv: Boolean,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    header: (@Composable () -> Unit)? = null,
    onForgot: (() -> Unit)? = null,
    onComplete: suspend (String) -> String?
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val firstKey = remember { FocusRequester() }

    fun add(digit: Char) {
        if (busy || pin.length >= PIN_LENGTH) return
        pin += digit
        error = null
        if (pin.length == PIN_LENGTH) {
            busy = true
            val entered = pin
            scope.launch {
                val problem = onComplete(entered)
                busy = false
                if (problem != null) {
                    error = problem
                    pin = ""
                }
            }
        }
    }

    fun deleteLast() {
        if (!busy && pin.isNotEmpty()) pin = pin.dropLast(1)
    }

    if (isTv) {
        LaunchedEffect(Unit) { runCatching { firstKey.requestFocus() } }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AppSurface,
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 360.dp)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val digit = digitFor(event.key)
                    when {
                        digit != null -> { add(digit); true }
                        event.key == Key.Backspace || event.key == Key.Delete -> { deleteLast(); true }
                        else -> false
                    }
                }
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                header?.let {
                    it()
                    Spacer(Modifier.height(12.dp))
                }
                Text(title, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                if (subtitle != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(subtitle, color = TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(PIN_LENGTH) { i ->
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .background(if (i < pin.length) TextPrimary else AppSurfaceVariant, CircleShape)
                        )
                    }
                }
                Box(Modifier.height(36.dp), contentAlignment = Alignment.Center) {
                    when {
                        busy -> CircularProgressIndicator(color = MoviepireRed, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        error != null -> Text(error.orEmpty(), color = MoviepireRed, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                }
                val rows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEachIndexed { rowIndex, row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEachIndexed { colIndex, digit ->
                                PadKey(
                                    label = digit.toString(),
                                    onClick = { add(digit) },
                                    modifier = if (rowIndex == 0 && colIndex == 0) Modifier.focusRequester(firstKey) else Modifier
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Spacer(Modifier.size(KEY_SIZE))
                        PadKey(label = "0", onClick = { add('0') })
                        PadKey(
                            icon = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = stringResource(R.string.pin_delete),
                            onClick = { deleteLast() }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onForgot != null) {
                        TextButton(onClick = onForgot) { Text(stringResource(R.string.pin_forgot), color = TextSecondary) }
                    }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.account_cancel), color = TextSecondary) }
                }
            }
        }
    }
}

private val KEY_SIZE = 64.dp

private fun digitFor(key: Key): Char? = when (key) {
    Key.Zero, Key.NumPad0 -> '0'
    Key.One, Key.NumPad1 -> '1'
    Key.Two, Key.NumPad2 -> '2'
    Key.Three, Key.NumPad3 -> '3'
    Key.Four, Key.NumPad4 -> '4'
    Key.Five, Key.NumPad5 -> '5'
    Key.Six, Key.NumPad6 -> '6'
    Key.Seven, Key.NumPad7 -> '7'
    Key.Eight, Key.NumPad8 -> '8'
    Key.Nine, Key.NumPad9 -> '9'
    else -> null
}

@Composable
private fun PadKey(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    icon: ImageVector? = null,
    contentDescription: String? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (focused) MoviepireRed else AppSurfaceVariant,
        border = if (focused) BorderStroke(2.dp, TextPrimary) else null,
        interactionSource = interaction,
        modifier = modifier.size(KEY_SIZE)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (label != null) {
                Text(label, color = if (focused) Color.White else TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            } else if (icon != null) {
                Icon(icon, contentDescription = contentDescription, tint = if (focused) Color.White else TextPrimary)
            }
        }
    }
}

/**
 * A new 4-digit PIN, typed twice. [title] asks for it the first time; the second time the
 * dialog asks for it again.
 */
@Composable
fun NewPinDialog(
    title: String,
    subtitle: String,
    isTv: Boolean,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var first by remember { mutableStateOf<String?>(null) }
    PinPadDialog(
        title = if (first == null) title else stringResource(R.string.pin_confirm_title),
        subtitle = subtitle,
        isTv = isTv,
        onDismiss = onDismiss,
        onComplete = { pin ->
            val chosen = first
            when {
                chosen == null -> {
                    first = pin
                    // An empty "error" clears the dots for the second entry, with nothing shown.
                    ""
                }
                chosen == pin -> {
                    onDone(pin)
                    null
                }
                else -> {
                    first = null
                    context.getString(R.string.pin_mismatch)
                }
            }
        }
    )
}

/** One line of text, such as a name. [onSave] returns an error to show, or null when saved. */
@Composable
fun TextFieldDialog(
    title: String,
    label: String,
    initial: String,
    onDismiss: () -> Unit,
    onSave: suspend (String) -> String?
) {
    var value by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val save = {
        if (!busy && value.isNotBlank()) {
            busy = true
            scope.launch {
                error = onSave(value)
                busy = false
            }
        }
    }
    AccountAlertDialog(
        title = title,
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.account_save),
        confirmEnabled = value.isNotBlank() && !busy,
        busy = busy,
        onConfirm = { save() }
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it.take(MAX_NAME_LENGTH); error = null },
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            colors = accountFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        ErrorLine(error)
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AccountAlertDialog(
        title = title,
        onDismiss = onDismiss,
        confirmLabel = confirmLabel,
        confirmEnabled = true,
        busy = false,
        onConfirm = onConfirm
    ) {
        Text(message, color = TextSecondary, fontSize = 14.sp)
    }
}

@Composable
private fun AccountAlertDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    confirmEnabled: Boolean,
    busy: Boolean,
    onConfirm: () -> Unit,
    extraButton: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppSurface,
        title = { Text(title, color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = { Column { content() } },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                if (busy) {
                    CircularProgressIndicator(color = MoviepireRed, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text(confirmLabel, color = if (confirmEnabled) MoviepireRed else TextMuted, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            Row {
                extraButton?.invoke()
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.account_cancel), color = TextSecondary) }
            }
        }
    )
}

@Composable
fun accountFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MoviepireRed,
    unfocusedBorderColor = AppBorder,
    focusedLabelColor = MoviepireRed,
    unfocusedLabelColor = TextMuted,
    cursorColor = MoviepireRed,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedContainerColor = AppBackground,
    unfocusedContainerColor = AppBackground
)

@Composable
private fun ErrorLine(error: String?) {
    if (error != null) {
        Spacer(Modifier.height(8.dp))
        Text(error, color = MoviepireRed, fontSize = 13.sp)
    }
}
