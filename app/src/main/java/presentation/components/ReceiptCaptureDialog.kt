package com.gebetabirr.ethiopia.presentation.components

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R

/** Captures a receipt thumbnail locally so the user can refer to it while entering the transaction. */
@Composable
fun ReceiptCaptureDialog(
    onContinueToEntry: () -> Unit,
    onDismiss: () -> Unit
) {
    var receiptImage by remember { mutableStateOf<Bitmap?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { image ->
        if (image != null) receiptImage = image
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.receipt_capture_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                receiptImage?.let { image ->
                    Image(
                        bitmap = image.asImageBitmap(),
                        contentDescription = stringResource(R.string.receipt_photo_preview),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp)
                    )
                }
                Text(
                    stringResource(
                        if (receiptImage == null) R.string.receipt_capture_hint
                        else R.string.receipt_photo_captured
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onContinueToEntry) {
                Text(stringResource(R.string.continue_manual_entry))
            }
        },
        dismissButton = {
            TextButton(onClick = { cameraLauncher.launch(null) }) {
                Text(stringResource(if (receiptImage == null) R.string.capture_receipt else R.string.retake_receipt))
            }
        }
    )
}
