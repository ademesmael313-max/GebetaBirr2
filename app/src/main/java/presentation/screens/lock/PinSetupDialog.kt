package com.gebetabirr.ethiopia.presentation.screens.lock

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R

@Composable
fun PinSetupDialog(
    dismissible: Boolean,
    recovery: Boolean = false,
    onDismissRequest: () -> Unit,
    onPinSaved: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val pinsMatch = pin.length == 4 && confirmation.length == 4 && pin == confirmation

    AlertDialog(
        onDismissRequest = { if (dismissible) onDismissRequest() },
        title = {
            Text(
                stringResource(
                    if (recovery) R.string.pin_recovery_title else R.string.pin_setup_title
                )
            )
        },
        text = {
            Column {
                Text(
                    stringResource(
                        if (recovery) R.string.pin_recovery_description
                        else R.string.pin_setup_description
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { char -> char in '0'..'9' }.take(4) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.new_pin)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirmation,
                    onValueChange = { confirmation = it.filter { char -> char in '0'..'9' }.take(4) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.confirm_pin)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                if (confirmation.length == 4 && !pinsMatch) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.pin_mismatch),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = pinsMatch,
                onClick = { onPinSaved(pin) }
            ) {
                Text(stringResource(R.string.save_pin))
            }
        },
        dismissButton = {
            if (dismissible) {
                TextButton(onClick = onDismissRequest) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}
