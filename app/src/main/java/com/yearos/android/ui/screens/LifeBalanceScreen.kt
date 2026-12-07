package com.yearos.android.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLargeTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.rememberYearOsHaptics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun LifeBalanceScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onSaveCheckIn: (
        health: Int,
        career: Int,
        finances: Int,
        relationships: Int,
        personalGrowth: Int,
        mentalWellbeing: Int,
        recreation: Int,
    ) -> Unit,
    onSaveCheckInWithResult: (
        (
            health: Int,
            career: Int,
            finances: Int,
            relationships: Int,
            personalGrowth: Int,
            mentalWellbeing: Int,
            recreation: Int,
            onResult: (Boolean, String?) -> Unit,
        ) -> Unit
    )? = null,
) {
    val ext = LocalYearOsColors.current
    val latest = state.lifeBalanceEntries.firstOrNull()

    var hydratedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var hasUserEdited by rememberSaveable { mutableStateOf(false) }
    var health by rememberSaveable { mutableIntStateOf(latest?.health ?: 5) }
    var career by rememberSaveable { mutableIntStateOf(latest?.career ?: 5) }
    var finances by rememberSaveable { mutableIntStateOf(latest?.finances ?: 5) }
    var relationships by rememberSaveable { mutableIntStateOf(latest?.relationships ?: 5) }
    var personalGrowth by rememberSaveable { mutableIntStateOf(latest?.personalGrowth ?: 5) }
    var mentalWellbeing by rememberSaveable { mutableIntStateOf(latest?.mentalWellbeing ?: 5) }
    var recreation by rememberSaveable { mutableIntStateOf(latest?.recreation ?: 5) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(latest?.id) {
        if (latest != null && hydratedId != latest.id && !hasUserEdited) {
            health = latest.health
            career = latest.career
            finances = latest.finances
            relationships = latest.relationships
            personalGrowth = latest.personalGrowth
            mentalWellbeing = latest.mentalWellbeing
            recreation = latest.recreation
            hydratedId = latest.id
        }
    }

    val axes = listOf(
        "Health" to health,
        "Career" to career,
        "Finances" to finances,
        "Relationships" to relationships,
        "Growth" to personalGrowth,
        "Well-being" to mentalWellbeing,
        "Recreation" to recreation,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "Life Balance",
            subtitle = if (latest == null) "First check-in" else "Last checked ${CalendarEngine.formatShortMonthDayYear(latest.dateIso)}",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
        )

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = YearOsSpacing.PageMargin)
                .padding(bottom = YearOsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Lg),
        ) {
            // Dynamic 7-Axis Radar Canvas
            YearOsCard {
                val webColor = MaterialTheme.colorScheme.outlineVariant
                val fillColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                val strokeColor = MaterialTheme.colorScheme.primary
                val labelColor = MaterialTheme.colorScheme.onSurface
                val labelStyle = MaterialTheme.typography.labelSmall.copy(color = labelColor)
                val textMeasurer = rememberTextMeasurer()
                val scores = axes.map { it.second }
                val radarSummary = axes.joinToString { "${it.first} ${it.second} out of 10" }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(
                        modifier = Modifier
                            .size(264.dp)
                            .semantics { contentDescription = "Life Balance radar: $radarSummary" }
                            .testTag("life_balance_radar"),
                    ) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxRadius = size.minDimension * 0.33f
                        val labelRadius = maxRadius + 18.dp.toPx()
                        val count = scores.size
                        val step = (2f * PI.toFloat()) / count

                        for (ring in 1..5) {
                            val r = maxRadius * (ring / 5f)
                            val ringPath = Path()
                            for (i in 0 until count) {
                                val angle = -PI.toFloat() / 2f + i * step
                                val x = center.x + r * cos(angle)
                                val y = center.y + r * sin(angle)
                                if (i == 0) ringPath.moveTo(x, y) else ringPath.lineTo(x, y)
                            }
                            ringPath.close()
                            drawPath(ringPath, color = webColor, style = Stroke(width = 1.dp.toPx()))
                        }

                        for (i in 0 until count) {
                            val angle = -PI.toFloat() / 2f + i * step
                            val x = center.x + maxRadius * cos(angle)
                            val y = center.y + maxRadius * sin(angle)
                            drawLine(webColor, center, Offset(x, y), strokeWidth = 1.dp.toPx())

                            val measured = textMeasurer.measure(axes[i].first, style = labelStyle)
                            val lx = center.x + labelRadius * cos(angle) - (measured.size.width / 2f)
                            val ly = center.y + labelRadius * sin(angle) - (measured.size.height / 2f)
                            val clampedX = lx.coerceIn(0f, (size.width - measured.size.width).coerceAtLeast(0f))
                            val clampedY = ly.coerceIn(0f, (size.height - measured.size.height).coerceAtLeast(0f))
                            drawText(
                                textLayoutResult = measured,
                                topLeft = Offset(clampedX, clampedY),
                            )
                        }

                        val dataPath = Path()
                        scores.forEachIndexed { idx, value ->
                            val ratio = (value.coerceIn(1, 10)) / 10f
                            val angle = -PI.toFloat() / 2f + idx * step
                            val x = center.x + maxRadius * ratio * cos(angle)
                            val y = center.y + maxRadius * ratio * sin(angle)
                            if (idx == 0) dataPath.moveTo(x, y) else dataPath.lineTo(x, y)
                        }
                        dataPath.close()
                        drawPath(dataPath, color = fillColor)
                        drawPath(dataPath, color = strokeColor, style = Stroke(width = 2.5.dp.toPx()))
                    }
                }
            }

            // Domain Sliders
            YearOsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Rate your current alignment (1 – 10)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasUserEdited) {
                        Surface(
                            shape = RoundedCornerShape(YearOsRadius.Full),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.testTag("balance_unsaved_badge"),
                        ) {
                            Text(
                                text = "Unsaved",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.warning,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                BalanceSliderRow("Health", health) { health = it; hasUserEdited = true; errorMsg = null }
                BalanceSliderRow("Career", career) { career = it; hasUserEdited = true; errorMsg = null }
                BalanceSliderRow("Finances", finances) { finances = it; hasUserEdited = true; errorMsg = null }
                BalanceSliderRow("Relationships", relationships) { relationships = it; hasUserEdited = true; errorMsg = null }
                BalanceSliderRow("Personal Growth", personalGrowth) { personalGrowth = it; hasUserEdited = true; errorMsg = null }
                BalanceSliderRow("Mental Well-being", mentalWellbeing) { mentalWellbeing = it; hasUserEdited = true; errorMsg = null }
                BalanceSliderRow("Recreation", recreation) { recreation = it; hasUserEdited = true; errorMsg = null }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = errorMsg!!,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            YearOsPrimaryButton(
                text = if (isSaving) "Saving..." else "Save check-in",
                enabled = !isSaving,
                onClick = {
                    val withResult = onSaveCheckInWithResult
                    if (withResult != null) {
                        isSaving = true
                        withResult(
                            health, career, finances, relationships, personalGrowth, mentalWellbeing, recreation,
                        ) { ok, msg ->
                            isSaving = false
                            if (ok) {
                                hasUserEdited = false
                                errorMsg = null
                            } else {
                                errorMsg = msg ?: "Unable to save check-in."
                            }
                        }
                    } else {
                        onSaveCheckIn(
                            health, career, finances, relationships, personalGrowth, mentalWellbeing, recreation,
                        )
                        hasUserEdited = false
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("life_balance_save_button"),
            )

            if (state.lifeBalanceEntries.isNotEmpty()) {
                YearOsCard {
                    Text(
                        text = "Check-in history",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    state.lifeBalanceEntries.take(6).forEachIndexed { idx, entry ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val avg = (entry.health + entry.career + entry.finances + entry.relationships +
                            entry.personalGrowth + entry.mentalWellbeing + entry.recreation) / 7f
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = YearOsSpacing.Sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = CalendarEngine.formatShortMonthDayYear(entry.dateIso),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = String.format("Avg %.1f / 10", avg),
                                style = MonoLargeTextStyle,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceSliderRow(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
) {
    val haptics = rememberYearOsHaptics()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "$value / 10",
                style = MonoLargeTextStyle,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { raw ->
                val stepped = raw.roundToInt().coerceIn(1, 10)
                if (stepped != value) {
                    haptics.tick()
                }
                onChange(stepped)
            },
            valueRange = 1f..10f,
            steps = 8,
            modifier = Modifier.testTag("balance_slider_${label.lowercase().replace(" ", "_")}"),
        )
    }
}
