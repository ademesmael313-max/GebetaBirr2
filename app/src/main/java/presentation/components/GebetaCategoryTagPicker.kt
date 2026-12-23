package com.gebetabirr.ethiopia.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.LabelOff
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.TransactionCategoryIds

internal data class CategoryTagOption(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color
)

@Composable
internal fun transactionCategoryOptions(customTags: List<CustomTransactionTag>): List<CategoryTagOption> {
    val scheme = MaterialTheme.colorScheme
    return listOf(
        CategoryTagOption(
            TransactionCategoryIds.UNCATEGORIZED,
            stringResource(R.string.category_uncategorized),
            Icons.Default.LabelOff,
            scheme.onSurfaceVariant
        ),
        CategoryTagOption(
            TransactionCategoryIds.FOOD,
            stringResource(R.string.category_food),
            Icons.Default.Restaurant,
            scheme.secondary
        ),
        CategoryTagOption(
            TransactionCategoryIds.TRANSPORT,
            stringResource(R.string.category_transport),
            Icons.Default.DirectionsBus,
            scheme.tertiary
        ),
        CategoryTagOption(
            TransactionCategoryIds.RENT,
            stringResource(R.string.category_rent),
            Icons.Default.Home,
            scheme.primary
        ),
        CategoryTagOption(
            TransactionCategoryIds.UTILITIES,
            stringResource(R.string.category_utilities),
            Icons.Default.Bolt,
            scheme.error
        ),
        CategoryTagOption(
            TransactionCategoryIds.SHOPPING,
            stringResource(R.string.category_shopping),
            Icons.Default.ShoppingBag,
            scheme.secondary
        ),
        CategoryTagOption(
            TransactionCategoryIds.HEALTH,
            stringResource(R.string.category_health),
            Icons.Default.FavoriteBorder,
            scheme.tertiary
        ),
        CategoryTagOption(
            TransactionCategoryIds.SALARY,
            stringResource(R.string.category_salary),
            Icons.Default.Payments,
            scheme.primary
        ),
        CategoryTagOption(
            TransactionCategoryIds.TRANSFER,
            stringResource(R.string.category_transfer),
            Icons.Default.SwapHoriz,
            scheme.onSurfaceVariant
        ),
        CategoryTagOption(
            TransactionCategoryIds.OTHER,
            stringResource(R.string.category_other),
            Icons.Default.MoreHoriz,
            scheme.onSurfaceVariant
        )
    ) + customTags.map { tag ->
        CategoryTagOption(tag.id, tag.name, Icons.Default.Label, scheme.primary)
    }
}

/** Category chips and an optional, expandable note editor for transaction correction/details. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GebetaCategoryTagPicker(
    selectedCategoryId: String?,
    note: String,
    customTags: List<CustomTransactionTag>,
    onCategorySelected: (String?) -> Unit,
    onNoteChanged: (String) -> Unit,
    onCreateCustomTag: (String) -> Unit,
    onRenameCustomTag: (String, String) -> Unit,
    onDeleteCustomTag: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = transactionCategoryOptions(customTags)
    val selectedId = selectedCategoryId
        ?.takeIf { id -> options.any { it.id == id } }
        ?: TransactionCategoryIds.UNCATEGORIZED
    val haptics = LocalHapticFeedback.current
    var noteExpanded by remember { mutableStateOf(note.isNotBlank()) }
    var showTagManager by remember { mutableStateOf(false) }
    val manageAccessibility = stringResource(R.string.category_tag_manage_accessibility)
    val noteStateDescription = stringResource(
        if (noteExpanded) R.string.transaction_note_expanded
        else R.string.transaction_note_collapsed
    )
    val noteAccessibility = stringResource(R.string.transaction_note_accessibility)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.transaction_category),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            TextButton(
                onClick = { showTagManager = true },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = manageAccessibility
                    },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Category,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.category_tag_manage))
            }
        }

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                val selected = selectedId == option.id
                CategoryOptionPill(
                    option = option,
                    selected = selected,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCategorySelected(option.id)
                    }
                )
            }
        }

        TextButton(
            onClick = { noteExpanded = !noteExpanded },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics {
                    stateDescription = noteStateDescription
                },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                stringResource(
                    if (noteExpanded) R.string.transaction_note_hide
                    else if (note.isBlank()) R.string.transaction_note_add
                    else R.string.transaction_note_edit
                )
            )
        }

        AnimatedVisibility(
            visible = noteExpanded,
            enter = expandVertically(
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f)
            ) + fadeIn(tween(160, easing = FastOutSlowInEasing)),
            exit = shrinkVertically(
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 440f)
            ) + fadeOut(tween(120))
        ) {
            OutlinedTextField(
                value = note,
                onValueChange = { onNoteChanged(it.take(TransactionCategoryIds.MAX_NOTE_LENGTH)) },
                label = { Text(stringResource(R.string.transaction_note)) },
                placeholder = { Text(stringResource(R.string.transaction_note_hint)) },
                supportingText = {
                    Text(
                        stringResource(
                            R.string.transaction_note_character_count,
                            note.length,
                            TransactionCategoryIds.MAX_NOTE_LENGTH
                        )
                    )
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = noteAccessibility
                    }
            )
        }
    }

    if (showTagManager) {
        CustomTransactionTagManagerDialog(
            tags = customTags,
            onCreate = onCreateCustomTag,
            onRename = onRenameCustomTag,
            onDelete = { id ->
                if (id == selectedCategoryId) onCategorySelected(TransactionCategoryIds.UNCATEGORIZED)
                onDeleteCustomTag(id)
            },
            onDismiss = { showTagManager = false }
        )
    }
}

@Composable
private fun CategoryOptionPill(
    option: CategoryTagOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember(option.id) { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 520f),
        label = "category-pill-scale-${option.id}"
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) option.tint.copy(alpha = 0.16f)
        else scheme.surfaceVariant.copy(alpha = 0.42f),
        animationSpec = tween(190, easing = FastOutSlowInEasing),
        label = "category-pill-container-${option.id}"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) option.tint else scheme.outline.copy(alpha = 0.5f),
        animationSpec = tween(190, easing = FastOutSlowInEasing),
        label = "category-pill-border-${option.id}"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) option.tint else scheme.onSurfaceVariant,
        animationSpec = tween(170),
        label = "category-pill-content-${option.id}"
    )
    val selectionState = stringResource(
        if (selected) R.string.category_tag_selected else R.string.category_tag_not_selected
    )
    val accessibilityLabel = stringResource(
        R.string.category_tag_accessibility,
        option.label,
        selectionState
    )
    val shape = RoundedCornerShape(24.dp)

    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(containerColor, shape)
            .border(1.dp, borderColor, shape)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
                interactionSource = interactionSource,
                indication = null
            )
            .semantics { contentDescription = accessibilityLabel }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = option.icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = option.label,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Compact, theme-aware category label used on transaction rows and details. */
@Composable
fun GebetaCategoryTagBadge(
    categoryId: String?,
    customTags: List<CustomTransactionTag>,
    modifier: Modifier = Modifier
) {
    val options = transactionCategoryOptions(customTags)
    val id = categoryId
        ?.takeIf { candidate -> options.any { it.id == candidate } }
        ?: TransactionCategoryIds.UNCATEGORIZED
    val option = options.first { it.id == id }
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)

    Surface(
        modifier = modifier.heightIn(min = 28.dp),
        color = option.tint.copy(alpha = 0.12f),
        contentColor = option.tint,
        shape = shape,
        border = androidx.compose.foundation.BorderStroke(1.dp, option.tint.copy(alpha = 0.36f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = option.icon,
                contentDescription = null,
                tint = option.tint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = option.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (option.tint == scheme.onSurfaceVariant) scheme.onSurfaceVariant else option.tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Horizontally scrollable category filters displayed alongside type/provider filters. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GebetaCategoryFilterRail(
    selectedCategoryId: String?,
    customTags: List<CustomTransactionTag>,
    onCategorySelected: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = transactionCategoryOptions(customTags)
    val haptics = LocalHapticFeedback.current
    val allLabel = stringResource(R.string.transactions_category_filter_all)
    val allState = stringResource(
        if (selectedCategoryId == null) R.string.category_tag_selected
        else R.string.category_tag_not_selected
    )
    val allAccessibility = stringResource(R.string.category_tag_accessibility, allLabel, allState)

    androidx.compose.foundation.lazy.LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "category-filter-all") {
            CategoryFilterPill(
                id = "all",
                label = allLabel,
                icon = Icons.Default.Category,
                tint = MaterialTheme.colorScheme.primary,
                selected = selectedCategoryId == null,
                accessibilityLabel = allAccessibility,
                onClick = {
                    if (selectedCategoryId != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCategorySelected(null)
                }
            )
        }
        items(
            count = options.size,
            key = { index -> "category-filter-${options[index].id}" }
        ) { index ->
            val option = options[index]
            val selected = selectedCategoryId == option.id
            val selectionState = stringResource(
                if (selected) R.string.category_tag_selected else R.string.category_tag_not_selected
            )
            val accessibilityLabel = stringResource(
                R.string.category_tag_accessibility,
                option.label,
                selectionState
            )
            CategoryFilterPill(
                id = option.id,
                label = option.label,
                icon = option.icon,
                tint = option.tint,
                selected = selected,
                accessibilityLabel = accessibilityLabel,
                onClick = {
                    if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCategorySelected(option.id)
                }
            )
        }
    }
}

@Composable
private fun CategoryFilterPill(
    id: String,
    label: String,
    icon: ImageVector,
    tint: Color,
    selected: Boolean,
    accessibilityLabel: String,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        targetValue = if (selected) tint.copy(alpha = 0.16f) else scheme.surfaceVariant.copy(alpha = 0.42f),
        animationSpec = tween(180),
        label = "category-filter-container-$id"
    )
    val border by animateColorAsState(
        targetValue = if (selected) tint else scheme.outline.copy(alpha = 0.45f),
        animationSpec = tween(180),
        label = "category-filter-border-$id"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) tint else scheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "category-filter-label-$id"
    )
    val shape = RoundedCornerShape(24.dp)

    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(container, shape)
            .border(1.dp, border, shape)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton
            )
            .semantics {
                contentDescription = accessibilityLabel
                stateDescription = accessibilityLabel
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = labelColor, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CustomTransactionTagManagerDialog(
    tags: List<CustomTransactionTag>,
    onCreate: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var tagName by remember { mutableStateOf("") }
    var editingTag by remember { mutableStateOf<CustomTransactionTag?>(null) }
    var deleteTarget by remember { mutableStateOf<CustomTransactionTag?>(null) }
    val cleanName = tagName.trim()
    val duplicate = cleanName.isNotEmpty() && tags.any { tag ->
        tag.name.equals(cleanName, ignoreCase = true) && tag.id != editingTag?.id
    }
    val canSave = cleanName.isNotEmpty() &&
        cleanName.length <= TransactionCategoryIds.MAX_CUSTOM_NAME_LENGTH &&
        !duplicate

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.category_tag_manage_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (tags.isEmpty()) {
                    Text(
                        text = stringResource(R.string.category_tag_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    tags.forEach { tag ->
                        val renameAccessibility = stringResource(
                            R.string.category_tag_rename_accessibility,
                            tag.name
                        )
                        val deleteAccessibility = stringResource(
                            R.string.category_tag_delete_accessibility,
                            tag.name
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Label,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = tag.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            )
                            IconButton(
                                onClick = {
                                    editingTag = tag
                                    tagName = tag.name
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics {
                                        contentDescription = renameAccessibility
                                    }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { deleteTarget = tag },
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics {
                                        contentDescription = deleteAccessibility
                                    }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = tagName,
                    onValueChange = {
                        tagName = it.take(TransactionCategoryIds.MAX_CUSTOM_NAME_LENGTH)
                    },
                    label = {
                        Text(
                            stringResource(
                                if (editingTag == null) R.string.category_tag_new_name
                                else R.string.category_tag_rename_label
                            )
                        )
                    },
                    supportingText = {
                        when {
                            duplicate -> Text(stringResource(R.string.category_tag_duplicate_error))
                            else -> Text(
                                stringResource(
                                    R.string.category_tag_character_count,
                                    tagName.length,
                                    TransactionCategoryIds.MAX_CUSTOM_NAME_LENGTH
                                )
                            )
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    if (editingTag == null) onCreate(cleanName)
                    else onRename(editingTag!!.id, cleanName)
                    tagName = ""
                    editingTag = null
                }
            ) {
                Text(
                    stringResource(
                        if (editingTag == null) R.string.category_tag_create
                        else R.string.category_tag_save
                    )
                )
            }
        },
        dismissButton = {
            Row {
                if (editingTag != null) {
                    TextButton(
                        onClick = {
                            editingTag = null
                            tagName = ""
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.category_tag_cancel_edit))
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.close))
                }
            }
        }
    )

    deleteTarget?.let { tag ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.category_tag_delete_title)) },
            text = {
                Text(stringResource(R.string.category_tag_delete_confirmation, tag.name))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(tag.id)
                        if (editingTag?.id == tag.id) {
                            editingTag = null
                            tagName = ""
                        }
                        deleteTarget = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.category_tag_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteTarget = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.category_tag_cancel_delete))
                }
            }
        )
    }
}
