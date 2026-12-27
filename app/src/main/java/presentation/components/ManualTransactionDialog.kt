package com.gebetabirr.ethiopia.presentation.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.util.VoiceEntryParser
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarLocale
import com.gebetabirr.ethiopia.presentation.calendar.LocalCalendarSystem
import com.gebetabirr.ethiopia.util.DateUtils
import kotlinx.coroutines.delay

@Composable
fun ManualTransactionDialog(
    visible: Boolean,
    accounts: List<BankAccount>,
    initialType: TransactionType = TransactionType.DEBIT,
    initialDescription: String = "",
    actionType: String = MorphingEntryActionTypes.MANUAL,
    sharedTransition: SharedCardTransitionContext? = null,
    onSave: (String, TransactionType, Double, String, Long, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isTransferEntry = actionType == MorphingEntryActionTypes.TRANSFER
    val entryTitle = stringResource(
        if (isTransferEntry) R.string.quick_transfer else R.string.add_manual_entry
    )
    val actionIcon = when (actionType) {
        MorphingEntryActionTypes.TRANSFER -> Icons.Rounded.SwapHoriz
        MorphingEntryActionTypes.RECEIPT -> Icons.Rounded.ReceiptLong
        else -> Icons.Rounded.Edit
    }

    var bankCode by remember(accounts) {
        mutableStateOf(accounts.firstOrNull()?.bankCode ?: BankRegistry.allBanks.firstOrNull()?.code.orEmpty())
    }
    var type by remember(initialType) { mutableStateOf(initialType) }
    var amountText by remember { mutableStateOf("") }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }
    var counterparty by remember { mutableStateOf("") }
    var timestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    var bankMenuExpanded by remember { mutableStateOf(false) }
    var voiceMessage by remember { mutableStateOf("") }
    var heardPhrase by remember { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var amplitude by remember { mutableFloatStateOf(0f) }
    var suppressNextRecognizerError by remember { mutableStateOf(false) }
    var highlightVersion by remember { mutableIntStateOf(0) }
    var fieldsHighlighted by remember { mutableStateOf(false) }
    var previousVisible by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible && !previousVisible) {
            bankCode = accounts.firstOrNull()?.bankCode
                ?: BankRegistry.allBanks.firstOrNull()?.code.orEmpty()
            type = initialType
            amountText = ""
            description = initialDescription
            counterparty = ""
            timestamp = System.currentTimeMillis()
            bankMenuExpanded = false
            voiceMessage = ""
            heardPhrase = ""
            isListening = false
            amplitude = 0f
            suppressNextRecognizerError = false
            highlightVersion = 0
            fieldsHighlighted = false
        } else if (!visible && previousVisible) {
            suppressNextRecognizerError = true
            isListening = false
            amplitude = 0f
        }
        previousVisible = visible
    }

    val onDeviceRecognizer = remember(context, visible) {
        if (visible && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            null
        }
    }
    val speechIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
    }

    LaunchedEffect(highlightVersion) {
        if (highlightVersion > 0) {
            repeat(2) {
                fieldsHighlighted = true
                delay(190)
                fieldsHighlighted = false
                delay(150)
            }
        }
    }

    DisposableEffect(onDeviceRecognizer) {
        onDeviceRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                voiceMessage = context.getString(R.string.voice_listening)
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                // Android reports a dB-style level; map it to a stable, bounded visual amplitude.
                amplitude = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
                amplitude = 0f
                voiceMessage = context.getString(R.string.voice_processing)
            }

            override fun onError(error: Int) {
                isListening = false
                amplitude = 0f
                if (suppressNextRecognizerError) {
                    suppressNextRecognizerError = false
                } else {
                    voiceMessage = context.getString(R.string.voice_try_again)
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                amplitude = 0f
                val phrase = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                val draft = VoiceEntryParser.parse(
                    phrase,
                    fallbackDescription = context.getString(R.string.voice_entry_fallback)
                )
                if (draft == null) {
                    voiceMessage = context.getString(R.string.voice_could_not_parse)
                } else {
                    amountText = draft.amount.toString()
                    type = draft.type
                    description = draft.description
                    timestamp = draft.timestamp
                    heardPhrase = phrase
                    voiceMessage = context.getString(R.string.voice_draft_ready)
                    highlightVersion++
                }
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        onDispose {
            onDeviceRecognizer?.cancel()
            onDeviceRecognizer?.destroy()
        }
    }

    fun startRecognition() {
        if (!visible) return
        val recognizer = onDeviceRecognizer
        if (recognizer == null) {
            voiceMessage = context.getString(R.string.voice_offline_unavailable)
            return
        }
        suppressNextRecognizerError = false
        heardPhrase = ""
        amplitude = 0f
        isListening = true
        voiceMessage = context.getString(R.string.voice_listening)
        runCatching { recognizer.startListening(speechIntent) }
            .onFailure {
                isListening = false
                voiceMessage = context.getString(R.string.voice_try_again)
            }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (visible && granted) {
            startRecognition()
        } else if (visible) {
            isListening = false
            voiceMessage = context.getString(R.string.voice_permission_needed)
        }
    }

    fun toggleVoiceEntry() {
        if (isListening) {
            suppressNextRecognizerError = true
            onDeviceRecognizer?.cancel()
            isListening = false
            amplitude = 0f
            voiceMessage = context.getString(R.string.voice_stopped)
            return
        }
        if (onDeviceRecognizer == null) {
            voiceMessage = context.getString(R.string.voice_offline_unavailable)
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startRecognition()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val parsedAmount = amountText.trim().replace(",", "").toDoubleOrNull()
    val bankName = BankRegistry.findByCode(bankCode)?.name ?: bankCode
    val canSave = bankCode.isNotBlank() && parsedAmount != null && parsedAmount > 0.0
    val displayedVoiceMessage = if (voiceMessage.isBlank()) {
        stringResource(R.string.voice_offline_unavailable)
    } else {
        voiceMessage
    }

    GebetaMorphingEntrySheet(
        visible = visible,
        actionType = actionType,
        title = entryTitle,
        actionIcon = actionIcon,
        sharedTransition = sharedTransition,
        onDismiss = onDismiss
    ) { fieldsVisible ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                StaggeredEntryField(index = 0, visible = fieldsVisible) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.voice_entry_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.voice_entry_privacy),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        GebetaVoiceWaveformButton(
                            isListening = isListening,
                            amplitude = amplitude,
                            isAvailable = onDeviceRecognizer != null,
                            onToggleListening = ::toggleVoiceEntry
                        )
                    }
                }

                if (voiceMessage.isNotBlank() || onDeviceRecognizer == null) {
                    StaggeredEntryField(index = 1, visible = fieldsVisible) {
                        Text(
                            text = displayedVoiceMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (heardPhrase.isNotBlank()) {
                    StaggeredEntryField(index = 2, visible = fieldsVisible) {
                        Text(
                            text = stringResource(R.string.voice_confirmation, heardPhrase),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                StaggeredEntryField(index = 3, visible = fieldsVisible) {
                    Box {
                        OutlinedButton(
                            onClick = { bankMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(bankName.ifBlank { stringResource(R.string.select_bank) })
                        }
                        DropdownMenu(
                            expanded = bankMenuExpanded,
                            onDismissRequest = { bankMenuExpanded = false },
                            modifier = Modifier.heightIn(max = 360.dp)
                        ) {
                            BankRegistry.allBanks.forEach { bank ->
                                DropdownMenuItem(
                                    text = { Text(bank.name) },
                                    onClick = { bankCode = bank.code; bankMenuExpanded = false }
                                )
                            }
                        }
                    }
                }

                StaggeredEntryField(index = 4, visible = fieldsVisible) {
                    DraftFieldHighlight(highlighted = fieldsHighlighted) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = type == TransactionType.DEBIT,
                                onClick = { type = TransactionType.DEBIT },
                                label = { Text(stringResource(R.string.expense)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = type == TransactionType.CREDIT,
                                onClick = { type = TransactionType.CREDIT },
                                label = { Text(stringResource(R.string.income)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                StaggeredEntryField(index = 5, visible = fieldsVisible) {
                    DraftFieldHighlight(highlighted = fieldsHighlighted) {
                        Text(
                            text = stringResource(
                                R.string.entry_transaction_date_label,
                                stringResource(R.string.transaction_date),
                                DateUtils.formatDate(
                                    timestamp,
                                    LocalCalendarSystem.current,
                                    LocalCalendarLocale.current
                                )
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        )
                    }
                }

                StaggeredEntryField(index = 6, visible = fieldsVisible) {
                    DraftFieldHighlight(highlighted = fieldsHighlighted) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text(stringResource(R.string.amount)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                StaggeredEntryField(index = 7, visible = fieldsVisible) {
                    DraftFieldHighlight(highlighted = fieldsHighlighted) {
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text(stringResource(R.string.description)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                StaggeredEntryField(index = 8, visible = fieldsVisible) {
                    OutlinedTextField(
                        value = counterparty,
                        onValueChange = { counterparty = it },
                        label = { Text(stringResource(R.string.counterparty_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            StaggeredEntryField(index = 9, visible = fieldsVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                    Spacer(Modifier.weight(1f))
                    PrimaryGlowingButton(
                        enabled = canSave,
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = {
                            parsedAmount?.let {
                                onSave(
                                    bankCode,
                                    type,
                                    it,
                                    description,
                                    timestamp,
                                    counterparty.trim().takeIf { it.isNotBlank() }
                                )
                            }
                        }
                    ) {
                        Text(stringResource(R.string.save))
                    }
                }
            }
        }
    }
}

@Composable
private fun StaggeredEntryField(
    index: Int,
    visible: Boolean,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMillis = 180, delayMillis = index * 38)) +
            slideInVertically(
                animationSpec = tween(durationMillis = 220, delayMillis = index * 38),
                initialOffsetY = { height -> height / 5 }
            ),
        label = "entry-field-entrance-$index"
    ) {
        content()
    }
}
