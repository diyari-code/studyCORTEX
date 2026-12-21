package com.studycortex.pro.ui.revision

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.engine.RevisionEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexIconActionButton
import com.studycortex.pro.ui.components.CortexSegmentedBar
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.components.categoryTagStyle
import com.studycortex.pro.ui.state.RevSubTab
import com.studycortex.pro.ui.theme.CortexColors

@Composable
fun RevisionScreen(
    appState: AppStateSnapshot,
    selectedDate: String,
    realTodayStr: String,
    subTab: RevSubTab,
    onSelectSubTab: (RevSubTab) -> Unit,
    onEvaluateRevision: (RevisionItem) -> Unit,
    onDeleteRevision: (RevisionItem) -> Unit
) {
    val partitions = remember(appState.revisions, selectedDate, realTodayStr) {
        RevisionEngine.partitionRevisionsForDate(appState.revisions, selectedDate, realTodayStr)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "rev_hdr") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "ACTIVE RECALL QUEUE",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = CortexColors.TextSecondary
                )
                CortexSegmentedBar(
                    options = listOf(
                        "Overdue & Today (${partitions.pendingCount})",
                        "Upcoming (${partitions.upcoming.size})"
                    ),
                    selectedIndex = if (subTab == RevSubTab.DUE) 0 else 1,
                    onSelect = { idx -> onSelectSubTab(if (idx == 0) RevSubTab.DUE else RevSubTab.UPCOMING) }
                )
            }
        }

        val list = if (subTab == RevSubTab.DUE) partitions.dueAndCompletedToday else partitions.upcoming
        if (list.isEmpty()) {
            item(key = "rev_empty") {
                CortexCard(bg = CortexColors.BgSubtle) {
                    Text(
                        if (subTab == RevSubTab.DUE) "All caught up! No revisions due or completed on $selectedDate."
                        else "No upcoming spaced-repetition revisions scheduled after $selectedDate.",
                        fontSize = 12.5.sp,
                        color = CortexColors.TextMuted
                    )
                }
            }
        } else {
            items(list, key = { "rev_${it.id}" }) { rev ->
                val isCompleted = rev.status == "COMPLETED"
                val isOverdue = !isCompleted && rev.scheduledDate < selectedDate
                val cat = NormalizationEngine.inferSubjectCategory(rev.subject, appState)
                CortexCard(
                    border = when {
                        isCompleted -> CortexColors.SuccessBorder
                        isOverdue -> CortexColors.DangerBorder
                        else -> CortexColors.Border
                    },
                    padding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                CortexTag(rev.subject, categoryTagStyle(cat))
                                CortexTag(
                                    text = rev.stage,
                                    style = when {
                                        isCompleted -> TagStyle.SUCCESS
                                        isOverdue -> TagStyle.DANGER
                                        else -> TagStyle.WARNING
                                    }
                                )
                                if (isOverdue) {
                                    CortexTag("OVERDUE", TagStyle.DANGER)
                                } else if (isCompleted) {
                                    CortexTag("DONE • ${rev.understanding}/5", TagStyle.SUCCESS)
                                }
                            }
                            Text(
                                rev.topic,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isCompleted) CortexColors.TextMuted else CortexColors.Text,
                                textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None
                            )
                            Text(
                                if (isCompleted) "Completed: ${rev.completedDate}" else "Scheduled: ${rev.scheduledDate}",
                                fontSize = 11.sp,
                                color = CortexColors.TextMuted
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!isCompleted) {
                                Button(
                                    onClick = { onEvaluateRevision(rev) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isOverdue) CortexColors.Danger else CortexColors.Warning
                                    ),
                                    shape = RoundedCornerShape(9.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text(
                                        "Recall",
                                        color = if (isOverdue) androidx.compose.ui.graphics.Color.White else CortexColors.Bg,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                            CortexIconActionButton(
                                isDanger = true,
                                contentDescription = "Delete revision",
                                onClick = { onDeleteRevision(rev) }
                            )
                        }
                    }
                }
            }
        }
    }
}
