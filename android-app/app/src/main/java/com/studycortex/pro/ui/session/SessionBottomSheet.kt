package com.studycortex.pro.ui.session

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.PlannedSession
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.ui.components.CortexDropdownSelector
import com.studycortex.pro.ui.components.CortexOutlinedField
import com.studycortex.pro.ui.components.TopicChipPicker
import com.studycortex.pro.ui.components.cortexTextFieldColors
import com.studycortex.pro.ui.state.SessionSheetMode
import com.studycortex.pro.ui.state.SessionSheetState
import com.studycortex.pro.ui.theme.CortexColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionBottomSheet(
    sheetState: SessionSheetState,
    appState: AppStateSnapshot,
    selectedDate: String,
    onDismiss: () -> Unit,
    onSaveSession: (StudySession, Boolean, Boolean) -> Unit,
    onSavePlan: (PlannedSession) -> Unit
) {
    val edit = sheetState.editingSession
    val editPlan = sheetState.editingPlan
    val isPlan = sheetState.mode == SessionSheetMode.PLAN
    val isEditPlan = isPlan && editPlan != null
    val isEdit = sheetState.mode == SessionSheetMode.EDIT && edit != null
    val isComplete = sheetState.mode == SessionSheetMode.COMPLETE

    val rawInitialSubject = edit?.subject ?: editPlan?.subject ?: sheetState.prefillSubject
    val rawInitialCategory = edit?.category ?: editPlan?.category ?: sheetState.prefillCategory

    var category by remember(sheetState) {
        val resolved = rawInitialCategory.ifBlank {
            if (rawInitialSubject.isNotBlank()) NormalizationEngine.inferSubjectCategory(rawInitialSubject, appState)
            else "SCHOOL"
        }.uppercase()
        mutableStateOf(resolved)
    }
    var subject by remember(sheetState) {
        val defaults = NormalizationEngine.SUBJECT_CATEGORIES[category].orEmpty()
        mutableStateOf(rawInitialSubject.ifBlank { defaults.firstOrNull() ?: "Mathematics" })
    }
    val categorySubjects = remember(category, appState, subject) {
        val defaults = NormalizationEngine.SUBJECT_CATEGORIES[category].orEmpty()
        val extra = NormalizationEngine.getKnownSubjects(appState).filter { subj ->
            NormalizationEngine.inferSubjectCategory(subj, appState) == category
        }
        val combined = (defaults + extra).distinctBy { it.lowercase() }.ifEmpty { NormalizationEngine.DEFAULT_SUBJECTS_FLAT }
        if (subject.isNotBlank() && combined.none { it.equals(subject, ignoreCase = true) }) {
            combined + subject
        } else {
            combined
        }
    }

    var chapter by remember(sheetState) {
        mutableStateOf(edit?.chapter ?: editPlan?.chapter ?: sheetState.prefillChapter.ifBlank { "General" })
    }
    var topic by remember(sheetState) { mutableStateOf(edit?.topic ?: editPlan?.topic ?: sheetState.prefillTopic) }
    var sessionType by remember(sheetState) {
        mutableStateOf(NormalizationEngine.canonicalizeSessionType(edit?.type ?: editPlan?.type ?: sheetState.prefillType))
    }
    var plannedMinStr by remember(sheetState) {
        mutableStateOf((edit?.plannedMin ?: editPlan?.dur ?: sheetState.prefillPlannedDuration).toString())
    }
    var actualMinStr by remember(sheetState) {
        mutableStateOf((edit?.actualMin ?: sheetState.prefillActualDuration).toString())
    }
    var understanding by remember(sheetState) { mutableIntStateOf(edit?.understanding ?: 4) }
    var qAttemptedStr by remember(sheetState) { mutableStateOf((edit?.qAttempted ?: 0).toString()) }
    var qCorrectStr by remember(sheetState) { mutableStateOf((edit?.qCorrect ?: 0).toString()) }
    var qHintsStr by remember(sheetState) { mutableStateOf((edit?.qHints ?: 0).toString()) }
    var notes by remember(sheetState) { mutableStateOf(edit?.notes ?: "") }
    var autoR1 by remember(sheetState) { mutableStateOf(true) }
    var showAdvanced by remember(sheetState) {
        mutableStateOf(isEdit && ((edit?.qAttempted ?: 0) > 0 || (edit?.notes ?: "").isNotBlank() || (edit?.qHints ?: 0) > 0))
    }
    var errorMsg by remember(sheetState) { mutableStateOf("") }

    val effectiveDate = edit?.date ?: editPlan?.date ?: sheetState.targetDate.ifBlank { selectedDate }

    val topicSuggestions = remember(subject, appState.syllabus) {
        appState.syllabus
            .filter { it.subject.equals(subject, ignoreCase = true) }
            .map { it.topic }
            .distinctBy { it.lowercase() }
    }

    val title = when {
        isEditPlan -> "Edit Planned Task"
        isPlan -> "Plan Study Task"
        isEdit -> "Edit Study Session"
        isComplete -> "Complete Active Session"
        else -> "Log Study Session"
    }

    val sessionTypes = NormalizationEngine.SESSION_TYPES

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CortexColors.CardBg,
        contentColor = CortexColors.Text,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(CortexColors.BorderStrong)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
            Text(
                text = if (isComplete) {
                    "Date: $effectiveDate • Planned: ${sheetState.prefillPlannedDuration}m • Timer: ${NormalizationEngine.formatTimerSeconds(sheetState.elapsedSecondsSnapshot)}"
                } else {
                    "Date: $effectiveDate"
                },
                fontSize = 11.5.sp,
                color = CortexColors.TextMuted
            )

            // Category chips
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("SCHOOL", "OLYMPIAD", "FOUNDATION").forEach { cat ->
                    val active = category == cat
                    val accent = when (cat) {
                        "OLYMPIAD" -> CortexColors.Olympiad
                        "FOUNDATION" -> CortexColors.Foundation
                        else -> CortexColors.School
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) accent.copy(alpha = 0.18f) else CortexColors.Surface2)
                            .border(1.dp, if (active) accent.copy(alpha = 0.55f) else CortexColors.Border, RoundedCornerShape(9.dp))
                            .clickable {
                                category = cat
                                val defaults = NormalizationEngine.SUBJECT_CATEGORIES[cat].orEmpty()
                                val extra = NormalizationEngine.getKnownSubjects(appState).filter { subj ->
                                    NormalizationEngine.inferSubjectCategory(subj, appState) == cat
                                }
                                val nextList = (defaults + extra).distinctBy { it.lowercase() }
                                if (nextList.isNotEmpty() && nextList.none { it.equals(subject, ignoreCase = true) }) {
                                    subject = nextList.first()
                                }
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(cat, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (active) accent else CortexColors.TextMuted)
                    }
                }
            }

            CortexDropdownSelector(
                label = "SUBJECT",
                options = categorySubjects,
                selected = subject,
                onSelect = { subject = it }
            )

            CortexOutlinedField(
                value = chapter,
                onValueChange = { chapter = it },
                label = "Chapter / Unit",
                placeholder = "e.g., Kinematics"
            )

            CortexOutlinedField(
                value = topic,
                onValueChange = { topic = it; errorMsg = "" },
                label = "Topic *",
                placeholder = "e.g., Projectile Motion"
            )

            if (topicSuggestions.isNotEmpty()) {
                TopicChipPicker(
                    title = "QUICK PICK FROM SYLLABUS",
                    candidates = topicSuggestions,
                    selectedLowerSet = setOf(topic.trim().lowercase()),
                    onToggle = { picked ->
                        topic = picked
                        val matched = appState.syllabus.firstOrNull {
                            it.subject.equals(subject, ignoreCase = true) && it.topic.equals(picked, ignoreCase = true)
                        }
                        if (matched != null && matched.chapter.isNotBlank()) {
                            chapter = matched.chapter
                        }
                    }
                )
            }

            CortexDropdownSelector(
                label = "SESSION TYPE",
                options = sessionTypes,
                selected = if (sessionType in sessionTypes) sessionType else "New learning",
                onSelect = { sessionType = it }
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = plannedMinStr,
                    onValueChange = { plannedMinStr = it.filter { ch -> ch.isDigit() }.take(4); errorMsg = "" },
                    label = { Text("Planned (min)", fontSize = 12.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = cortexTextFieldColors(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                if (!isPlan) {
                    OutlinedTextField(
                        value = actualMinStr,
                        onValueChange = { actualMinStr = it.filter { ch -> ch.isDigit() }.take(4); errorMsg = "" },
                        label = { Text("Actual (min)", fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = cortexTextFieldColors(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (!isPlan) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "CONCEPTUAL UNDERSTANDING ($understanding/5)",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CortexColors.TextMuted
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { lvl ->
                            val selected = understanding == lvl
                            val accent = when (lvl) {
                                1, 2 -> CortexColors.DangerText
                                3 -> CortexColors.WarningText
                                else -> CortexColors.SuccessText
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accent.copy(alpha = 0.2f) else CortexColors.Surface2)
                                    .border(1.dp, if (selected) accent else CortexColors.Border, RoundedCornerShape(10.dp))
                                    .clickable { understanding = lvl }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lvl.toString(), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (selected) accent else CortexColors.TextSecondary)
                            }
                        }
                    }
                }

                // Expandable Advanced Section
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CortexColors.Surface2)
                        .border(1.dp, CortexColors.Border, RoundedCornerShape(10.dp))
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Questions, Hints & Notes (Optional)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CortexColors.TextSecondary)
                    Icon(
                        if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = CortexColors.TextMuted
                    )
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = qAttemptedStr,
                                onValueChange = { qAttemptedStr = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Q Att", fontSize = 11.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = cortexTextFieldColors(),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = qCorrectStr,
                                onValueChange = { qCorrectStr = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Q Cor", fontSize = 11.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = cortexTextFieldColors(),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = qHintsStr,
                                onValueChange = { qHintsStr = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Hints", fontSize = 11.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = cortexTextFieldColors(),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        CortexOutlinedField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = "Notes / Key Takeaways",
                            placeholder = "Formulas, tricky steps, follow-ups...",
                            singleLine = false,
                            minLines = 2
                        )
                    }
                }

                if (!isEdit) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { autoR1 = !autoR1 },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = autoR1,
                            onCheckedChange = { autoR1 = it },
                            colors = CheckboxDefaults.colors(checkedColor = CortexColors.Primary, uncheckedColor = CortexColors.BorderStrong)
                        )
                        Text(
                            "Auto-schedule R1 Active Recall for tomorrow",
                            fontSize = 12.5.sp,
                            color = CortexColors.TextSecondary
                        )
                    }
                }
            }

            if (errorMsg.isNotEmpty()) {
                Text(errorMsg, fontSize = 12.sp, color = CortexColors.DangerText, fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(46.dp),
                    border = BorderStroke(1.dp, CortexColors.BorderStrong),
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Text("Cancel", color = CortexColors.TextSecondary, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        val cleanTopic = topic.trim()
                        if (cleanTopic.isEmpty()) {
                            errorMsg = "Please enter a topic name."
                            return@Button
                        }
                        val planned = plannedMinStr.toIntOrNull()
                        if (planned == null || planned !in 1..1440) {
                            errorMsg = "Planned duration must be between 1 and 1440 minutes."
                            return@Button
                        }
                        if (isPlan) {
                            onSavePlan(
                                PlannedSession(
                                    id = editPlan?.id ?: NormalizationEngine.generateId("plan"),
                                    date = effectiveDate,
                                    category = category,
                                    subject = subject,
                                    chapter = chapter.trim().ifEmpty { "General" },
                                    topic = cleanTopic,
                                    dur = planned,
                                    type = sessionType,
                                    status = editPlan?.status ?: "PLANNED"
                                )
                            )
                            return@Button
                        }
                        val actual = actualMinStr.toIntOrNull()
                        if (actual == null || actual !in 1..1440) {
                            errorMsg = "Actual duration must be between 1 and 1440 minutes."
                            return@Button
                        }
                        val qAtt = qAttemptedStr.toIntOrNull() ?: 0
                        val qCor = qCorrectStr.toIntOrNull() ?: 0
                        if (qCor > qAtt) {
                            errorMsg = "Correct questions ($qCor) cannot exceed attempted ($qAtt)."
                            return@Button
                        }
                        val qHints = qHintsStr.toIntOrNull() ?: 0
                        onSaveSession(
                            StudySession(
                                id = edit?.id ?: NormalizationEngine.generateId("ses"),
                                date = effectiveDate,
                                category = category,
                                subject = subject,
                                chapter = chapter.trim().ifEmpty { "General" },
                                topic = cleanTopic,
                                type = sessionType,
                                plannedMin = planned,
                                actualMin = actual,
                                understanding = understanding.coerceIn(1, 5),
                                qAttempted = qAtt,
                                qCorrect = qCor,
                                qHints = qHints,
                                notes = notes.trim()
                            ),
                            autoR1,
                            sheetState.matchesActiveSession
                        )
                    },
                    modifier = Modifier.weight(1.4f).height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Text(
                        text = when {
                            isEditPlan -> "Save Plan"
                            isPlan -> "Add to Plan"
                            isEdit -> "Save Changes"
                            else -> "Save Session"
                        },
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}
