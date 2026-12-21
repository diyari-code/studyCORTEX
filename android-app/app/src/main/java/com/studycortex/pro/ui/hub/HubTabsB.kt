package com.studycortex.pro.ui.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.engine.ReportAnalyticsEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.DoubtItem
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexIconActionButton
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.theme.CortexColors
import java.time.LocalDate
import java.time.YearMonth

fun LazyListScope.doubtsTabItems(
    appState: AppStateSnapshot,
    onAdd: () -> Unit,
    onEdit: (DoubtItem) -> Unit,
    onToggleStatus: (DoubtItem) -> Unit,
    onDelete: (DoubtItem) -> Unit
) {
    val openList = appState.doubts.filter { it.status == "OPEN" }.sortedByDescending { it.priority == "HIGH" }
    val resolvedList = appState.doubts.filter { it.status != "OPEN" }

    item(key = "dbt_hdr") {
        HubSectionHeader("OPEN DOUBTS (${openList.size})", "+ Add Doubt", onAdd)
    }
    if (openList.isEmpty()) {
        item(key = "dbt_empty") {
            CortexCard(bg = CortexColors.BgSubtle) {
                Text("No open doubts! Log tricky questions here so you don't forget to clarify them.", fontSize = 12.5.sp, color = CortexColors.TextMuted)
            }
        }
    } else {
        items(openList, key = { "dbt_o_${it.id}" }) { d ->
            DoubtCard(item = d, onEdit = { onEdit(d) }, onToggle = { onToggleStatus(d) }, onDelete = { onDelete(d) })
        }
    }
    if (resolvedList.isNotEmpty()) {
        item(key = "dbt_res_hdr") {
            Text("RESOLVED (${resolvedList.size})", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.SuccessText)
        }
        items(resolvedList, key = { "dbt_r_${it.id}" }) { d ->
            DoubtCard(item = d, onEdit = { onEdit(d) }, onToggle = { onToggleStatus(d) }, onDelete = { onDelete(d) })
        }
    }
}

@Composable
private fun DoubtCard(
    item: DoubtItem,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val isOpen = item.status == "OPEN"
    val prioStyle = when (item.priority) {
        "HIGH" -> TagStyle.DANGER
        "LOW" -> TagStyle.NEUTRAL
        else -> TagStyle.WARNING
    }
    CortexCard(
        border = if (isOpen && item.priority == "HIGH") CortexColors.DangerBorder else if (!isOpen) CortexColors.SuccessBorder else CortexColors.Border,
        padding = PaddingValues(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    CortexTag(item.subject, TagStyle.PRIMARY)
                    CortexTag(if (isOpen) item.priority else "RESOLVED", if (isOpen) prioStyle else TagStyle.SUCCESS)
                }
                Text(item.topic, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
                Text(item.text, fontSize = 12.sp, color = CortexColors.TextSecondary, lineHeight = 17.sp)
                Text("Logged: ${item.date}", fontSize = 10.5.sp, color = CortexColors.TextMuted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CortexIconActionButton(isDanger = false, contentDescription = "Edit doubt", onClick = onEdit)
                CortexIconActionButton(isDanger = true, contentDescription = "Delete doubt", onClick = onDelete)
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onToggle,
            border = BorderStroke(1.dp, if (isOpen) CortexColors.SuccessBorder else CortexColors.BorderStrong),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
            modifier = Modifier.height(30.dp)
        ) {
            Text(
                if (isOpen) "Mark Resolved" else "Reopen",
                color = if (isOpen) CortexColors.SuccessText else CortexColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

fun LazyListScope.calendarTabItems(
    appState: AppStateSnapshot,
    yearMonth: YearMonth,
    realToday: LocalDate,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToday: () -> Unit,
    onDaySelected: (String) -> Unit
) {
    val markers = ReportAnalyticsEngine.computeCalendarMonthMarkers(appState, yearMonth.year, yearMonth.monthValue)
    val realTodayStr = NormalizationEngine.formatLocalDate(realToday)
    val firstDay = yearMonth.atDay(1)
    val leadingBlanks = firstDay.dayOfWeek.value % 7 // Sun=0..Sat=6
    val totalDays = yearMonth.lengthOfMonth()

    item(key = "cal_card") {
        CortexCard(padding = PaddingValues(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onPrevMonth) { Text("‹ Prev", color = CortexColors.PrimaryText, fontWeight = FontWeight.Bold) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${yearMonth.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${yearMonth.year}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CortexColors.Text
                    )
                    Text("Today", fontSize = 10.sp, color = CortexColors.PrimaryText, modifier = Modifier.clickable(onClick = onJumpToday))
                }
                TextButton(onClick = onNextMonth) { Text("Next ›", color = CortexColors.PrimaryText, fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("S", "M", "T", "W", "T", "F", "S").forEach { wd ->
                    Text(
                        wd,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CortexColors.TextMuted
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            val cells = List(leadingBlanks) { 0 } + (1..totalDays).toList()
            val rows = cells.chunked(7)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (i in 0 until 7) {
                            val dayNum = row.getOrNull(i) ?: 0
                            if (dayNum == 0) {
                                Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                val iso = NormalizationEngine.formatLocalDate(yearMonth.atDay(dayNum))
                                val marker = markers[iso]
                                val isToday = iso == realTodayStr
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isToday) CortexColors.PrimaryLight else CortexColors.Surface2.copy(alpha = 0.55f))
                                        .border(1.dp, if (isToday) CortexColors.PrimaryBorder else Color.Transparent, RoundedCornerShape(8.dp))
                                        .clickable { onDaySelected(iso) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            dayNum.toString(),
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isToday) FontWeight.Black else FontWeight.SemiBold,
                                            color = if (isToday) CortexColors.PrimaryText else CortexColors.Text
                                        )
                                        if (marker != null) {
                                            Spacer(Modifier.height(2.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                if (marker.hasExam) Box(Modifier.size(5.dp).clip(CircleShape).background(CortexColors.Danger))
                                                if (marker.hasDueRevision) Box(Modifier.size(5.dp).clip(CircleShape).background(CortexColors.Warning))
                                                if (marker.hasEvent) Box(Modifier.size(5.dp).clip(CircleShape).background(CortexColors.School))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                LegendDot("Exam", CortexColors.Danger)
                LegendDot("Revision", CortexColors.Warning)
                LegendDot("Activity", CortexColors.School)
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 10.5.sp, color = CortexColors.TextMuted)
    }
}

fun LazyListScope.reportsTabItems(
    appState: AppStateSnapshot,
    realToday: LocalDate
) {
    val report = ReportAnalyticsEngine.computeMonthlyReport(appState, realToday)
    item(key = "rep_mastery") {
        CortexCard {
            Text("OVERALL PROBLEM MASTERY", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted, letterSpacing = 0.6.sp)
            Spacer(Modifier.height(4.dp))
            Text("${report.overallProblemMasteryPercent}%", fontSize = 28.sp, fontWeight = FontWeight.Black, color = CortexColors.PrimaryText)
            Text("Average problem proficiency across ${appState.syllabus.size} tracked syllabus topic(s)", fontSize = 11.5.sp, color = CortexColors.TextMuted)
        }
    }
    item(key = "rep_imp") {
        CortexCard(border = CortexColors.SuccessBorder) {
            Text("IMPROVING & MOMENTUM", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.SuccessText, letterSpacing = 0.6.sp)
            Spacer(Modifier.height(6.dp))
            report.improvingLines.forEach { line ->
                Text(line, fontSize = 12.5.sp, color = CortexColors.TextSecondary, lineHeight = 19.sp)
            }
        }
    }
    item(key = "rep_att") {
        CortexCard(border = CortexColors.WarningBorder) {
            Text("NEEDS ATTENTION", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.WarningText, letterSpacing = 0.6.sp)
            Spacer(Modifier.height(6.dp))
            report.attentionLines.forEach { line ->
                Text(line, fontSize = 12.5.sp, color = CortexColors.TextSecondary, lineHeight = 19.sp)
            }
        }
    }
    item(key = "rep_chart") {
        CortexCard {
            Text("4-MONTH STUDY VOLUME", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted, letterSpacing = 0.6.sp)
            Spacer(Modifier.height(12.dp))
            val bars = report.monthBars
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                bars.forEach { b ->
                    Text(b.valueLabel, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (b.isCurrent) CortexColors.PrimaryText else CortexColors.TextSecondary)
                }
            }
            Spacer(Modifier.height(4.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
                val count = bars.size.coerceAtLeast(1)
                val slotW = size.width / count
                val barW = slotW * 0.48f
                val maxH = size.height - 6f
                bars.forEachIndexed { idx, b ->
                    val bh = (maxH * b.heightFraction.coerceIn(0.02f, 1f))
                    val x = idx * slotW + (slotW - barW) / 2f
                    val y = size.height - bh
                    drawRoundRect(
                        color = if (b.isCurrent) CortexColors.Primary else CortexColors.Surface3,
                        topLeft = Offset(x, y),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                bars.forEach { b ->
                    Text(b.monthLabel, fontSize = 11.sp, fontWeight = if (b.isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold, color = if (b.isCurrent) CortexColors.Text else CortexColors.TextMuted)
                }
            }
        }
    }
}
