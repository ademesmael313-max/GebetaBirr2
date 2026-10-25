package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.SavingsGoal

@Composable
fun SavingsGoalDialog(
    goal: SavingsGoal,
    onSave: (SavingsGoal) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(goal) { mutableStateOf(goal.title) }
    var savedText by remember(goal) { mutableStateOf(goal.savedAmount.toString()) }
    var targetText by remember(goal) { mutableStateOf(goal.targetAmount.toString()) }
    val saved = savedText.trim().replace(",", "").toDoubleOrNull()
    val target = targetText.trim().replace(",", "").toDoubleOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_goal)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.goal_name)) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = savedText,
                    onValueChange = { savedText = it.filter { char -> char.isDigit() || char == '.' || char == ',' } },
                    label = { Text(stringResource(R.string.goal_saved_amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { char -> char.isDigit() || char == '.' || char == ',' } },
                    label = { Text(stringResource(R.string.goal_target_amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !title.isBlank() && saved != null && target != null && saved >= 0.0 && target > 0.0,
                onClick = {
                    if (saved != null && target != null) {
                        onSave(SavingsGoal(title.trim(), saved, target))
                    }
                }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
