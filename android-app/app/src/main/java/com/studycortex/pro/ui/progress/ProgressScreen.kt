package com.studycortex.pro.ui.progress

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.GoalItem
import com.studycortex.pro.domain.model.SyllabusTopic
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexIconActionButton
import com.studycortex.pro.ui.components.CortexProgressBar
import com.studycortex.pro.ui.components.CortexSegmentedBar
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.theme.CortexColors

@Composable
fun ProgressScreen(
    appState: AppStateSnapshot,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    onAddGoal: () -> Unit,
    onEditGoal: (GoalItem) -> Unit,
    onUpdateGoalProgress: (GoalItem, Int) -> Unit,
    onReopenGoal: (GoalItem) -> Unit,
    onDeleteGoal: (GoalItem) -> Unit,
    onDeleteTopic: (SyllabusTopic) -> Unit
) {
    val activeGoals = remember(appState.goals) { appState.goals.filter { it.status != "Completed" } }
    val completedGoals = remember(appState.goals) { appState.goals.filter { it.status == "Completed" } }

    val filteredSyllabus = remember(appState.syllabus, selectedCategory) {
        appState.syllabus.filter { it.category.equals(selectedCategory, ignoreCase = true) }
    }
    val groupedBySubject = remember(filteredSyllabus) {
        filteredSyllabus.groupBy { it.subject.ifBlank { "General" } }.toSortedMap()
    }

    val categories = listOf("SCHOOL", "OLYMPIAD", "FOUNDATION")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Goals Section
        item(key = "goals_hdr") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "ACTIVE GOALS (${activeGoals.size})",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = CortexColors.TextSecondary
                )
                TextButton(onClick = onAddGoal) {
                    Text("+ Add Goal", color = CortexColors.PrimaryText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        if (activeGoals.isEmpty()) {
            item(key = "goals_empty") {
                CortexCard(bg = CortexColors.BgSubtle) {
                    Text("No active goals. Tap \"+ Add Goal\" to set a weekly or exam target.", fontSize = 12.5.sp, color = CortexColors.TextMuted)
                }
            }
        } else {
            items(activeGoals, key = { "g_act_${it.id}" }) { goal ->
                ActiveGoalCard(
                    goal = goal,
                    onProgressCommit = { pct -> onUpdateGoalProgress(goal, pct) },
                    onEdit = { onEditGoal(goal) },
                    onDelete = { onDeleteGoal(goal) }
                )
            }
        }

        if (completedGoals.isNotEmpty()) {
            item(key = "goals_done_hdr") {
                Text(
                    "COMPLETED GOALS (${completedGoals.size})",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = CortexColors.SuccessText
                )
            }
            items(completedGoals, key = { "g_done_${it.id}" }) { goal ->
                CortexCard(border = CortexColors.SuccessBorder, padding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                goal.target,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CortexColors.TextMuted,
                                textDecoration = TextDecoration.LineThrough
                            )
                            Text("${goal.level} • 100%", fontSize = 11.sp, color = CortexColors.SuccessText)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = { onReopenGoal(goal) },
                                border = BorderStroke(1.dp, CortexColors.BorderStrong),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("Reopen", color = CortexColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            CortexIconActionButton(isDanger = true, contentDescription = "Delete goal", onClick = { onDeleteGoal(goal) })
                        }
                    }
                }
            }
        }

        // Syllabus Mastery Hierarchy
        item(key = "syl_hdr") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                Text(
                    "SYLLABUS MASTERY",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = CortexColors.TextSecondary
                )
                CortexSegmentedBar(
                    options = categories,
                    selectedIndex = categories.indexOf(selectedCategory.uppercase()).coerceAtLeast(0),
                    onSelect = { idx -> onSelectCategory(categories[idx]) }
                )
            }
        }

        if (groupedBySubject.isEmpty()) {
            item(key = "syl_empty") {
                CortexCard(bg = CortexColors.BgSubtle) {
                    Text(
                        "No topics tracked under $selectedCategory yet. Log a study session, problem, or test weak topic to auto-populate.",
                        fontSize = 12.5.sp,
                        color = CortexColors.TextMuted,
                        lineHeight = 18.sp
                    )
                }
            }
        } else {
            groupedBySubject.forEach { (subject, topics) ->
                item(key = "subj_$subject") {
                    Text(
                        "$subject (${topics.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CortexColors.PrimaryText,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                val byChapter = topics.groupBy { it.chapter.ifBlank { "General" } }.toSortedMap()
                byChapter.forEach { (chapter, chTopics) ->
                    item(key = "ch_${subject}_$chapter") {
                        CortexCard(padding = PaddingValues(12.dp)) {
                            Text(
                                chapter.uppercase(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CortexColors.TextMuted,
                                letterSpacing = 0.6.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                chTopics.forEach { tp ->
                                    SyllabusTopicRow(topic = tp, onDelete = { onDeleteTopic(tp) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveGoalCard(
    goal: GoalItem,
    onProgressCommit: (Int) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var sliderVal by remember(goal.id, goal.current) { mutableFloatStateOf(goal.current.toFloat()) }
    CortexCard(padding = PaddingValues(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    CortexTag(goal.level, TagStyle.PRIMARY)
                    if (goal.deadline.isNotBlank()) CortexTag("Due ${goal.deadline}", TagStyle.NEUTRAL)
                }
                Text(goal.target, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CortexIconActionButton(isDanger = false, contentDescription = "Edit goal", onClick = onEdit)
                CortexIconActionButton(isDanger = true, contentDescription = "Delete goal", onClick = onDelete)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = sliderVal,
                onValueChange = { sliderVal = it },
                onValueChangeFinished = { onProgressCommit(sliderVal.toInt()) },
                valueRange = 0f..100f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = CortexColors.PrimaryText,
                    activeTrackColor = CortexColors.Primary,
                    inactiveTrackColor = CortexColors.Surface3
                )
            )
            Spacer(Modifier.width(6.dp))
            Text("${sliderVal.toInt()}%", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.PrimaryText)
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { onProgressCommit((goal.current + 25).coerceAtMost(100)) },
                colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Surface3),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text("+25%", color = CortexColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SyllabusTopicRow(
    topic: SyllabusTopic,
    onDelete: () -> Unit
) {
    val badgeStyle = when (topic.status) {
        "MASTERED", "STRONG" -> TagStyle.SUCCESS
        "PRACTICING" -> TagStyle.PRIMARY
        "DEVELOPING", "LEARNING" -> TagStyle.WARNING
        else -> TagStyle.NEUTRAL
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(topic.topic, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CortexTag(topic.status, badgeStyle)
                    if (topic.lastStudied.isNotBlank()) {
                        Text("Last: ${topic.lastStudied}", fontSize = 10.sp, color = CortexColors.TextMuted)
                    }
                }
            }
            CortexIconActionButton(isDanger = true, contentDescription = "Delete topic", onClick = onDelete)
        }
        // Independent side-by-side Concept /5 & Problem % bars
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Concept", fontSize = 10.sp, color = CortexColors.TextMuted)
                    Text("${topic.conceptLevel}/5", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CortexColors.SuccessText)
                }
                CortexProgressBar(fraction = (topic.conceptLevel / 5.0).toFloat(), color = CortexColors.Success, height = 5.dp)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Problem", fontSize = 10.sp, color = CortexColors.TextMuted)
                    Text("${topic.problemLevel}%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CortexColors.PrimaryText)
                }
                CortexProgressBar(fraction = topic.problemLevel / 100f, color = CortexColors.Primary, height = 5.dp)
            }
        }
    }
}
