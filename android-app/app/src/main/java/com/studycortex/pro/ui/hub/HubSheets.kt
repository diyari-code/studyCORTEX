package com.studycortex.pro.ui.hub

import android.app.DatePickerDialog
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.DoubtItem
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.MistakeEntry
import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.TestRecord
import com.studycortex.pro.ui.components.CortexDropdownSelector
import com.studycortex.pro.ui.components.CortexOutlinedField
import com.studycortex.pro.ui.components.TopicChipPicker
import com.studycortex.pro.ui.components.cortexTextFieldColors
import com.studycortex.pro.ui.state.DoubtSheetState
import com.studycortex.pro.ui.state.ExamSheetState
import com.studycortex.pro.ui.state.MistakeSheetState
import com.studycortex.pro.ui.state.ProblemSheetState
import com.studycortex.pro.ui.state.TestSheetState
import com.studycortex.pro.ui.theme.CortexColors
import java.time.LocalDate

@Composable
private fun SheetDragHandle() {
    Box(
        modifier = Modifier
            .padding(top = 10.dp, bottom = 6.dp)
            .width(42.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(CortexColors.BorderStrong)
    )
}

@Composable
private fun DatePickerField(label: String, dateIso: String, onDatePicked: (String) -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CortexColors.BgSubtle)
            .border(1.dp, CortexColors.BorderStrong, RoundedCornerShape(10.dp))
            .clickable {
                val cur = NormalizationEngine.parseLocalDate(dateIso) ?: LocalDate.now()
                DatePickerDialog(
                    context,
                    { _, y, m, d -> onDatePicked(NormalizationEngine.formatLocalDate(LocalDate.of(y, m + 1, d))) },
                    cur.year,
                    cur.monthValue - 1,
                    cur.dayOfMonth
                ).show()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(label, fontSize = 10.sp, color = CortexColors.TextMuted, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(dateIso.ifBlank { "Pick date..." }, fontSize = 13.5.sp, color = CortexColors.Text, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SheetActionRow(saveLabel: String, onCancel: () -> Unit, onSave: () -> Unit, saveEnabled: Boolean = true) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.weight(1f).height(46.dp),
            border = BorderStroke(1.dp, CortexColors.BorderStrong),
            shape = RoundedCornerShape(11.dp)
        ) {
            Text("Cancel", color = CortexColors.TextSecondary, fontWeight = FontWeight.Bold)
        }
        Button(
            onClick = onSave,
            enabled = saveEnabled,
            modifier = Modifier.weight(1.4f).height(46.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
            shape = RoundedCornerShape(11.dp)
        ) {
            Text(saveLabel, color = Color.White, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProblemBottomSheet(
    sheetState: ProblemSheetState,
    appState: AppStateSnapshot,
    selectedDate: String,
    onDismiss: () -> Unit,
    onSave: (ProblemLog, Boolean) -> Unit
) {
    val edit = sheetState.editing
    val subjects = remember(appState) { NormalizationEngine.getKnownSubjects(appState) }
    var subject by remember(sheetState) { mutableStateOf((edit?.subject ?: sheetState.prefillSubject).ifBlank { subjects.firstOrNull() ?: "Physics" }) }
    var topic by remember(sheetState) { mutableStateOf(edit?.topic ?: sheetState.prefillTopic) }
    var source by remember(sheetState) { mutableStateOf(edit?.source ?: "") }
    var difficulty by remember(sheetState) { mutableStateOf(edit?.difficulty ?: "Medium") }
    var result by remember(sheetState) { mutableStateOf(edit?.result ?: "A") }
    var timeStr by remember(sheetState) { mutableStateOf((edit?.timeTaken ?: 5).toString()) }
    var chainMistake by remember(sheetState) { mutableStateOf(false) }
    var errorMsg by remember(sheetState) { mutableStateOf("") }

    val topicSuggestions = remember(subject, appState.syllabus) {
        appState.syllabus.filter { it.subject.equals(subject, ignoreCase = true) }.map { it.topic }.distinctBy { it.lowercase() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CortexColors.CardBg,
        contentColor = CortexColors.Text,
        dragHandle = { SheetDragHandle() }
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
            Text(if (edit != null) "Edit Problem Log" else "Log Problem", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
            CortexDropdownSelector("SUBJECT", subjects, subject, onSelect = { subject = it })
            CortexOutlinedField(topic, { topic = it; errorMsg = "" }, "Topic *", "e.g., Rotational Dynamics")
            if (topicSuggestions.isNotEmpty()) {
                TopicChipPicker("QUICK PICK FROM SYLLABUS", topicSuggestions, setOf(topic.trim().lowercase())) { topic = it }
            }
            CortexOutlinedField(source, { source = it; errorMsg = "" }, "Source / Question # *", "e.g., Irodov 1.42 / PYQ 2024")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CortexDropdownSelector("DIFFICULTY", listOf("Easy", "Medium", "Hard", "Olympiad"), difficulty, { difficulty = it }, Modifier.weight(1f))
                OutlinedTextField(
                    value = timeStr,
                    onValueChange = { timeStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Time (m)", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = cortexTextFieldColors(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(0.75f)
                )
            }
            val resultLabels = listOf(
                "A" to "A • Clean",
                "B" to "B • Minor Hint",
                "C" to "C • Major Hint",
                "D" to "D • Failed",
                "R" to "R • Redone"
            )
            Text("SOLVE RESULT", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                resultLabels.forEach { (code, lbl) ->
                    val active = result == code
                    val col = when (code) {
                        "A", "R" -> CortexColors.SuccessText
                        "B" -> CortexColors.WarningText
                        "C" -> CortexColors.PrimaryText
                        else -> CortexColors.DangerText
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) col.copy(alpha = 0.2f) else CortexColors.Surface2)
                            .border(1.dp, if (active) col else CortexColors.Border, RoundedCornerShape(8.dp))
                            .clickable {
                                result = code
                                if (edit == null && (code == "D" || code == "C")) chainMistake = true
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl.substringBefore(" •"), fontSize = 12.sp, fontWeight = FontWeight.Black, color = if (active) col else CortexColors.TextSecondary)
                    }
                }
            }
            if (edit == null) {
                Row(modifier = Modifier.fillMaxWidth().clickable { chainMistake = !chainMistake }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = chainMistake,
                        onCheckedChange = { chainMistake = it },
                        colors = CheckboxDefaults.colors(checkedColor = CortexColors.Primary, uncheckedColor = CortexColors.BorderStrong)
                    )
                    Text("Also log as Mistake in Mistake Notebook?", fontSize = 12.5.sp, color = CortexColors.TextSecondary)
                }
            }
            if (errorMsg.isNotEmpty()) Text(errorMsg, fontSize = 12.sp, color = CortexColors.DangerText, fontWeight = FontWeight.SemiBold)
            SheetActionRow(if (edit != null) "Save Changes" else "Save Problem", onDismiss, {
                val cleanTp = topic.trim()
                val cleanSrc = source.trim()
                if (cleanTp.isEmpty() || cleanSrc.isEmpty()) {
                    errorMsg = "Please enter both Topic and Source."
                    return@SheetActionRow
                }
                onSave(
                    ProblemLog(
                        id = edit?.id ?: NormalizationEngine.generateId("pr"),
                        date = edit?.date ?: selectedDate,
                        source = cleanSrc,
                        subject = subject,
                        topic = cleanTp,
                        difficulty = difficulty,
                        result = result,
                        timeTaken = (timeStr.toIntOrNull() ?: 5).coerceAtLeast(1)
                    ),
                    edit == null && chainMistake
                )
            })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamBottomSheet(
    sheetState: ExamSheetState,
    appState: AppStateSnapshot,
    defaultDate: String,
    onDismiss: () -> Unit,
    onSave: (ExamItem) -> Unit
) {
    val edit = sheetState.editing
    var name by remember(sheetState) { mutableStateOf(edit?.name ?: "") }
    var dateIso by remember(sheetState) { mutableStateOf(edit?.date ?: defaultDate) }
    var priority by remember(sheetState) { mutableStateOf(edit?.priority ?: "High") }
    var subjectsText by remember(sheetState) { mutableStateOf(edit?.subjects ?: "") }
    var syllabusText by remember(sheetState) { mutableStateOf(edit?.syllabus?.joinToString(", ") ?: "") }
    var errorMsg by remember(sheetState) { mutableStateOf("") }

    val knownSubjects = remember(appState) { NormalizationEngine.getKnownSubjects(appState) }
    val selectedSubjLower = remember(subjectsText) {
        NormalizationEngine.normalizeTopicList(subjectsText).map { it.lowercase() }.toSet()
    }
    val candidateTopics = remember(selectedSubjLower, appState.syllabus) {
        val pool = if (selectedSubjLower.isEmpty()) appState.syllabus
        else appState.syllabus.filter { it.subject.lowercase() in selectedSubjLower }
        pool.map { it.topic }.distinctBy { it.lowercase() }
    }
    val selectedSylLower = remember(syllabusText) {
        NormalizationEngine.normalizeTopicList(syllabusText).map { it.lowercase() }.toSet()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CortexColors.CardBg,
        contentColor = CortexColors.Text,
        dragHandle = { SheetDragHandle() }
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
            Text(if (edit != null) "Edit Exam" else "Add Upcoming Exam", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
            CortexOutlinedField(name, { name = it; errorMsg = "" }, "Exam Name *", "e.g., Mid-Term Physics")
            DatePickerField("EXAM DATE *", dateIso) { dateIso = it; errorMsg = "" }
            CortexDropdownSelector("PRIORITY", listOf("High", "Medium", "Low"), priority, onSelect = { priority = it })
            CortexOutlinedField(subjectsText, { subjectsText = it }, "Subjects (comma separated)", "e.g., Physics, Chemistry")
            TopicChipPicker("QUICK PICK SUBJECTS", knownSubjects, selectedSubjLower, maxItems = knownSubjects.size) { picked ->
                val cur = NormalizationEngine.normalizeTopicList(subjectsText).toMutableList()
                val idx = cur.indexOfFirst { it.equals(picked, ignoreCase = true) }
                if (idx >= 0) cur.removeAt(idx) else cur.add(picked)
                subjectsText = cur.joinToString(", ")
            }
            CortexOutlinedField(
                syllabusText,
                { syllabusText = it },
                "Syllabus Topics (optional, comma separated)",
                "Leave blank to track whole subject(s)",
                singleLine = false,
                minLines = 2
            )
            if (candidateTopics.isNotEmpty()) {
                TopicChipPicker("QUICK PICK SYLLABUS TOPICS", candidateTopics, selectedSylLower) { picked ->
                    val cur = NormalizationEngine.normalizeTopicList(syllabusText).toMutableList()
                    val idx = cur.indexOfFirst { it.equals(picked, ignoreCase = true) }
                    if (idx >= 0) cur.removeAt(idx) else cur.add(picked)
                    syllabusText = cur.joinToString(", ")
                }
            }
            if (errorMsg.isNotEmpty()) Text(errorMsg, fontSize = 12.sp, color = CortexColors.DangerText, fontWeight = FontWeight.SemiBold)
            SheetActionRow(if (edit != null) "Save Changes" else "Save Exam", onDismiss, {
                val cleanName = NormalizationEngine.normalizeWhitespace(name)
                val cleanDate = NormalizationEngine.normalizeDateStr(dateIso)
                if (cleanName.isEmpty()) {
                    errorMsg = "Please enter an exam name."
                    return@SheetActionRow
                }
                if (cleanDate.isEmpty()) {
                    errorMsg = "Please select a valid exam date."
                    return@SheetActionRow
                }
                val dup = appState.exams.any {
                    it.id != edit?.id &&
                        NormalizationEngine.normalizeWhitespace(it.name).equals(cleanName, ignoreCase = true) &&
                        NormalizationEngine.normalizeDateStr(it.date) == cleanDate
                }
                if (dup) {
                    errorMsg = "An exam named \"$cleanName\" is already scheduled on $cleanDate."
                    return@SheetActionRow
                }
                onSave(
                    ExamItem(
                        id = edit?.id ?: NormalizationEngine.generateId("ex"),
                        name = cleanName,
                        date = cleanDate,
                        subjects = subjectsText.trim().ifEmpty { "General" },
                        syllabus = NormalizationEngine.normalizeTopicList(syllabusText),
                        priority = priority
                    )
                )
            })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestBottomSheet(
    sheetState: TestSheetState,
    appState: AppStateSnapshot,
    selectedDate: String,
    onDismiss: () -> Unit,
    onSave: (TestRecord, String?, Boolean) -> Unit
) {
    val edit = sheetState.editing
    val subjects = remember(appState) { NormalizationEngine.getKnownSubjects(appState) }
    var linkedExam by remember(sheetState) { mutableStateOf(sheetState.convertFromExam) }
    var removeConvertedExam by remember(sheetState) { mutableStateOf(true) }

    val initSubject = remember(sheetState) {
        edit?.subject
            ?: linkedExam?.subjects?.split(',')?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() && !it.equals("general", ignoreCase = true) }
            ?: subjects.firstOrNull()
            ?: "Physics"
    }

    var name by remember(sheetState) { mutableStateOf(edit?.name ?: linkedExam?.name ?: "") }
    var subject by remember(sheetState) { mutableStateOf(initSubject) }
    var dateIso by remember(sheetState) { mutableStateOf(edit?.date ?: linkedExam?.date?.let { NormalizationEngine.normalizeDateStr(it).ifEmpty { selectedDate } } ?: selectedDate) }
    var maxMarksStr by remember(sheetState) { mutableStateOf(edit?.maxMarks?.let { ExamReadinessEngine.formatScoreNum(it) } ?: "40") }
    var obtainedStr by remember(sheetState) { mutableStateOf(edit?.marksObtained?.let { ExamReadinessEngine.formatScoreNum(it) } ?: "") }
    var qAttStr by remember(sheetState) { mutableStateOf(if ((edit?.qAttempted ?: 0) > 0) edit!!.qAttempted.toString() else "") }
    var qCorStr by remember(sheetState) { mutableStateOf(if ((edit?.qCorrect ?: 0) > 0) edit!!.qCorrect.toString() else "") }
    var weakTopicsText by remember(sheetState) { mutableStateOf(edit?.weakTopics ?: "") }
    var errorMsg by remember(sheetState) { mutableStateOf("") }

    val preview = remember(maxMarksStr, obtainedStr, qAttStr, qCorStr) {
        ExamReadinessEngine.validateTestPreview(maxMarksStr, obtainedStr, qAttStr, qCorStr)
    }
    val topicSuggestions = remember(subject, appState.syllabus) {
        appState.syllabus.filter { it.subject.equals(subject, ignoreCase = true) }.map { it.topic }.distinctBy { it.lowercase() }
    }
    val weakLower = remember(weakTopicsText) {
        NormalizationEngine.normalizeTopicList(weakTopicsText).map { it.lowercase() }.toSet()
    }

    val unloggedExams = remember(appState.exams, appState.tests) {
        appState.exams.filter { !ExamReadinessEngine.isExamResultLogged(it, appState.tests, appState) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CortexColors.CardBg,
        contentColor = CortexColors.Text,
        dragHandle = { SheetDragHandle() }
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
            Text(
                when {
                    edit != null -> "Edit Test Record"
                    linkedExam != null -> "Log Exam Score"
                    else -> "Log Test Result"
                },
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = CortexColors.Text
            )

            if (edit == null && unloggedExams.isNotEmpty()) {
                val examOptions = listOf("None (Standalone Test)") + unloggedExams.map { "${it.name} (${it.date})" }
                val selLabel = linkedExam?.let { "${it.name} (${it.date})" } ?: examOptions.first()
                CortexDropdownSelector("CONVERT FROM SCHEDULED EXAM", examOptions, selLabel, onSelect = { chosen ->
                    val match = unloggedExams.firstOrNull { "${it.name} (${it.date})" == chosen }
                    linkedExam = match
                    if (match != null) {
                        name = match.name
                        val normD = NormalizationEngine.normalizeDateStr(match.date)
                        if (normD.isNotEmpty()) dateIso = normD
                        val firstSubj = match.subjects.split(',').firstOrNull()?.trim()
                        if (!firstSubj.isNullOrEmpty() && !firstSubj.equals("general", ignoreCase = true)) {
                            subject = NormalizationEngine.normalizeSubjectName(firstSubj, appState)
                        }
                    }
                })
                if (linkedExam != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { removeConvertedExam = !removeConvertedExam },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = removeConvertedExam,
                            onCheckedChange = { removeConvertedExam = it },
                            colors = CheckboxDefaults.colors(checkedColor = CortexColors.Primary, uncheckedColor = CortexColors.BorderStrong)
                        )
                        Text("Remove converted exam from Upcoming list", fontSize = 12.sp, color = CortexColors.TextSecondary)
                    }
                }
            }

            CortexOutlinedField(name, { name = it; errorMsg = "" }, "Test Name *", "e.g., Unit Test 2")
            CortexDropdownSelector("SUBJECT", subjects, subject, onSelect = { subject = it })
            DatePickerField("TEST DATE", dateIso) { dateIso = it }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = obtainedStr,
                    onValueChange = { obtainedStr = it; errorMsg = "" },
                    label = { Text("Marks Got *", fontSize = 11.5.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = cortexTextFieldColors(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = maxMarksStr,
                    onValueChange = { maxMarksStr = it; errorMsg = "" },
                    label = { Text("Max Marks *", fontSize = 11.5.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = cortexTextFieldColors(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = qAttStr,
                    onValueChange = { qAttStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Q Attempted", fontSize = 11.5.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = cortexTextFieldColors(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = qCorStr,
                    onValueChange = { qCorStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Q Correct", fontSize = 11.5.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = cortexTextFieldColors(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            if (preview.visible) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (preview.isError) CortexColors.DangerBg else CortexColors.SuccessBg)
                        .border(1.dp, if (preview.isError) CortexColors.DangerBorder else CortexColors.SuccessBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        preview.message,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (preview.isError) CortexColors.DangerText else CortexColors.SuccessText
                    )
                }
            }

            CortexOutlinedField(
                weakTopicsText,
                { weakTopicsText = it },
                "Weak Topics (auto-schedules R1 revision)",
                "Comma separated topics",
                singleLine = false,
                minLines = 2
            )
            if (topicSuggestions.isNotEmpty()) {
                TopicChipPicker("QUICK PICK WEAK TOPICS", topicSuggestions, weakLower) { picked ->
                    val cur = NormalizationEngine.normalizeTopicList(weakTopicsText).toMutableList()
                    val idx = cur.indexOfFirst { it.equals(picked, ignoreCase = true) }
                    if (idx >= 0) cur.removeAt(idx) else cur.add(picked)
                    weakTopicsText = cur.joinToString(", ")
                }
            }

            if (errorMsg.isNotEmpty()) Text(errorMsg, fontSize = 12.sp, color = CortexColors.DangerText, fontWeight = FontWeight.SemiBold)
            SheetActionRow(
                saveLabel = if (edit != null) "Save Changes" else "Save Test",
                onCancel = onDismiss,
                saveEnabled = !preview.isError,
                onSave = {
                    val cleanName = name.trim()
                    val maxM = maxMarksStr.trim().toDoubleOrNull()
                    val obtM = obtainedStr.trim().toDoubleOrNull()
                    if (cleanName.isEmpty()) {
                        errorMsg = "Please enter a test name."
                        return@SheetActionRow
                    }
                    if (maxM == null || maxM <= 0.0 || obtM == null || obtM < 0.0) {
                        errorMsg = "Please enter valid Marks Obtained and Max Marks (> 0)."
                        return@SheetActionRow
                    }
                    if (preview.isError) {
                        errorMsg = preview.message
                        return@SheetActionRow
                    }
                    onSave(
                        TestRecord(
                            id = edit?.id ?: NormalizationEngine.generateId("t"),
                            name = cleanName,
                            subject = subject,
                            date = dateIso,
                            maxMarks = maxM,
                            marksObtained = obtM,
                            qAttempted = qAttStr.toIntOrNull() ?: 0,
                            qCorrect = qCorStr.toIntOrNull() ?: 0,
                            weakTopics = weakTopicsText.trim()
                        ),
                        if (edit == null) linkedExam?.id else null,
                        removeConvertedExam
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MistakeBottomSheet(
    sheetState: MistakeSheetState,
    appState: AppStateSnapshot,
    selectedDate: String,
    onDismiss: () -> Unit,
    onSave: (MistakeEntry) -> Unit
) {
    val edit = sheetState.editing
    val subjects = remember(appState) { NormalizationEngine.getKnownSubjects(appState) }
    var subject by remember(sheetState) { mutableStateOf((edit?.subject ?: sheetState.prefillSubject).ifBlank { subjects.firstOrNull() ?: "Physics" }) }
    var topic by remember(sheetState) { mutableStateOf(edit?.topic ?: sheetState.prefillTopic) }
    var problem by remember(sheetState) { mutableStateOf(edit?.problem ?: sheetState.prefillProblem) }
    var mistakeType by remember(sheetState) { mutableStateOf(edit?.mistakeType ?: "Conceptual") }
    var wrong by remember(sheetState) { mutableStateOf(edit?.wrong ?: "") }
    var correct by remember(sheetState) { mutableStateOf(edit?.correct ?: "") }
    var errorMsg by remember(sheetState) { mutableStateOf("") }

    val topicSuggestions = remember(subject, appState.syllabus) {
        appState.syllabus.filter { it.subject.equals(subject, ignoreCase = true) }.map { it.topic }.distinctBy { it.lowercase() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CortexColors.CardBg,
        contentColor = CortexColors.Text,
        dragHandle = { SheetDragHandle() }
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
            Text(if (edit != null) "Edit Mistake" else "Log Mistake", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
            CortexDropdownSelector("SUBJECT", subjects, subject, onSelect = { subject = it })
            CortexOutlinedField(topic, { topic = it; errorMsg = "" }, "Topic *", "e.g., Sign Convention")
            if (topicSuggestions.isNotEmpty()) {
                TopicChipPicker("QUICK PICK FROM SYLLABUS", topicSuggestions, setOf(topic.trim().lowercase())) { topic = it }
            }
            CortexOutlinedField(problem, { problem = it; errorMsg = "" }, "Problem / Source *", "e.g., Mock Test Q14")
            CortexDropdownSelector(
                "MISTAKE TYPE",
                listOf("Conceptual", "Calculation / Silly", "Formula / Recall", "Time / Misread"),
                mistakeType,
                onSelect = { mistakeType = it }
            )
            CortexOutlinedField(wrong, { wrong = it }, "What went wrong?", "Describe your mistake", singleLine = false, minLines = 2)
            CortexOutlinedField(correct, { correct = it }, "Correct approach / Rule", "How to avoid next time", singleLine = false, minLines = 2)
            if (errorMsg.isNotEmpty()) Text(errorMsg, fontSize = 12.sp, color = CortexColors.DangerText, fontWeight = FontWeight.SemiBold)
            SheetActionRow(if (edit != null) "Save Changes" else "Save Mistake", onDismiss, {
                if (topic.trim().isEmpty() || problem.trim().isEmpty()) {
                    errorMsg = "Please enter both Topic and Problem."
                    return@SheetActionRow
                }
                onSave(
                    MistakeEntry(
                        id = edit?.id ?: NormalizationEngine.generateId("m"),
                        date = edit?.date ?: selectedDate,
                        subject = subject,
                        topic = topic.trim(),
                        problem = problem.trim(),
                        mistakeType = mistakeType,
                        wrong = wrong.trim(),
                        correct = correct.trim()
                    )
                )
            })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoubtBottomSheet(
    sheetState: DoubtSheetState,
    appState: AppStateSnapshot,
    selectedDate: String,
    onDismiss: () -> Unit,
    onSave: (DoubtItem) -> Unit
) {
    val edit = sheetState.editing
    val subjects = remember(appState) { NormalizationEngine.getKnownSubjects(appState) }
    var subject by remember(sheetState) { mutableStateOf((edit?.subject ?: sheetState.prefillSubject).ifBlank { subjects.firstOrNull() ?: "Physics" }) }
    var topic by remember(sheetState) { mutableStateOf(edit?.topic ?: sheetState.prefillTopic) }
    var priority by remember(sheetState) { mutableStateOf(edit?.priority ?: "MEDIUM") }
    var text by remember(sheetState) { mutableStateOf(edit?.text ?: "") }
    var errorMsg by remember(sheetState) { mutableStateOf("") }

    val topicSuggestions = remember(subject, appState.syllabus) {
        appState.syllabus.filter { it.subject.equals(subject, ignoreCase = true) }.map { it.topic }.distinctBy { it.lowercase() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CortexColors.CardBg,
        contentColor = CortexColors.Text,
        dragHandle = { SheetDragHandle() }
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
            Text(if (edit != null) "Edit Doubt" else "Add Doubt", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
            CortexDropdownSelector("SUBJECT", subjects, subject, onSelect = { subject = it })
            CortexOutlinedField(topic, { topic = it; errorMsg = "" }, "Topic *", "e.g., Gauss Law")
            if (topicSuggestions.isNotEmpty()) {
                TopicChipPicker("QUICK PICK FROM SYLLABUS", topicSuggestions, setOf(topic.trim().lowercase())) { topic = it }
            }
            CortexDropdownSelector("PRIORITY", listOf("HIGH", "MEDIUM", "LOW"), priority, onSelect = { priority = it })
            CortexOutlinedField(text, { text = it; errorMsg = "" }, "Doubt Details *", "Write your exact question...", singleLine = false, minLines = 3)
            if (errorMsg.isNotEmpty()) Text(errorMsg, fontSize = 12.sp, color = CortexColors.DangerText, fontWeight = FontWeight.SemiBold)
            SheetActionRow(if (edit != null) "Save Changes" else "Save Doubt", onDismiss, {
                if (topic.trim().isEmpty() || text.trim().isEmpty()) {
                    errorMsg = "Please enter both Topic and Doubt Details."
                    return@SheetActionRow
                }
                onSave(
                    DoubtItem(
                        id = edit?.id ?: NormalizationEngine.generateId("d"),
                        date = edit?.date ?: selectedDate,
                        subject = subject,
                        topic = topic.trim(),
                        text = text.trim(),
                        priority = priority,
                        status = edit?.status ?: "OPEN"
                    )
                )
            })
        }
    }
}
