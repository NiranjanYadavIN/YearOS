package com.yearos.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing

@Composable
fun YearOsGoalSelectorField(
    goals: List<GoalEntity>,
    selectedGoalId: Long?,
    onSelectGoal: (Long?) -> Unit,
    label: String = "Linked goal",
    modifier: Modifier = Modifier,
) {
    val ext = LocalYearOsColors.current
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val selectedGoal = remember(goals, selectedGoalId) {
        goals.firstOrNull { it.id == selectedGoalId }
    }
    val displayTitle = when {
        selectedGoal == null -> "None (No linked goal)"
        selectedGoal.isArchived -> "${selectedGoal.title} (Archived)"
        else -> selectedGoal.title
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            onClick = {
                searchQuery = ""
                showPicker = true
            },
            shape = RoundedCornerShape(YearOsRadius.Lg),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, ext.subtleCardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("goal_selector_field"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = YearOsSpacing.Md, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Flag,
                        contentDescription = null,
                        tint = if (selectedGoal != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (selectedGoal != null) {
                            Text(
                                text = "${selectedGoal.category} · Due ${selectedGoal.dueDateIso}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = "Choose linked goal",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showPicker) {
        val sortedGoals = remember(goals, searchQuery) {
            val q = searchQuery.trim().lowercase()
            goals
                .filter { q.isBlank() || it.title.lowercase().contains(q) || it.category.lowercase().contains(q) }
                .sortedWith(compareBy<GoalEntity> { it.isArchived }.thenBy { it.isCompleted }.thenBy { it.dueDateIso })
        }
        AlertDialog(
            onDismissRequest = { showPicker = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Select linked goal",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        label = { Text("Search all goals (${goals.size})") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.testTag("goal_selector_clear_search"),
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("goal_selector_search"),
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    ) {
                        item(key = "none") {
                            GoalPickerRow(
                                title = "None (No linked goal)",
                                subtitle = "Keep this item standalone",
                                selected = selectedGoalId == null,
                                onClick = {
                                    onSelectGoal(null)
                                    showPicker = false
                                },
                                tag = "goal_selector_none",
                            )
                        }
                        if (sortedGoals.isEmpty()) {
                            item(key = "empty") {
                                Text(
                                    text = if (goals.isEmpty()) {
                                        "No goals created yet."
                                    } else {
                                        "No goals match \"$searchQuery\"."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = YearOsSpacing.Sm),
                                )
                            }
                        } else {
                            items(sortedGoals, key = { it.id }) { goal ->
                                val status = buildList {
                                    add(goal.category)
                                    add("Due ${goal.dueDateIso}")
                                    if (goal.isArchived) add("Archived")
                                    else if (goal.isCompleted) add("Completed")
                                }.joinToString(" · ")
                                GoalPickerRow(
                                    title = goal.title,
                                    subtitle = status,
                                    selected = selectedGoalId == goal.id,
                                    onClick = {
                                        onSelectGoal(goal.id)
                                        showPicker = false
                                    },
                                    tag = "goal_selector_option_${goal.id}",
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showPicker = false },
                    modifier = Modifier.testTag("goal_selector_close"),
                ) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
private fun GoalPickerRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(YearOsRadius.Md),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = YearOsSpacing.Md, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}
