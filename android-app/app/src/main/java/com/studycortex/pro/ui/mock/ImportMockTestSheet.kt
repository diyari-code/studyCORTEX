package com.studycortex.pro.ui.mock

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.studycortex.pro.domain.engine.MockTestEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.MockTest
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexDropdownSelector
import com.studycortex.pro.ui.components.CortexOutlinedField
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.components.cortexTextFieldColors
import com.studycortex.pro.ui.theme.CortexColors
import com.studycortex.pro.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImportMockTestSheet(
    appState: AppStateSnapshot,
    defaultDate: String,
    onDismiss: () -> Unit,
    onSaveMockTest: (MockTest, Boolean) -> Unit
) {
    val context = LocalContext.current
    var rawJson by remember { mutableStateOf("") }
    var fileError by remember { mutableStateOf("") }

    val parseResult = remember(rawJson, defaultDate) {
        if (rawJson.isBlank()) null
        else runCatching {
            MockTestEngine.parseMockTestJson(
                rawInput = rawJson,
                stateForInference = appState,
                defaultDate = defaultDate
            )
        }
    }

    val parsedPreview = parseResult?.getOrNull()
    val parsedTest = parsedPreview?.mockTest

    var titleOverride by remember { mutableStateOf("") }
    var categoryOverride by remember { mutableStateOf("FOUNDATION") }
    var subjectOverride by remember { mutableStateOf("Foundation Mathematics") }
    var durationOverrideStr by remember { mutableStateOf("30") }

    // Sync editable metadata whenever a newly pasted JSON parses cleanly
    LaunchedEffect(parsedTest?.title, parsedTest?.subject, parsedTest?.durationMin, parsedTest?.questions?.size) {
        if (parsedTest != null) {
            titleOverride = parsedTest.title
            categoryOverride = parsedTest.category.ifBlank { "FOUNDATION" }.uppercase()
            subjectOverride = parsedTest.subject
            durationOverrideStr = parsedTest.durationMin.toString()
        }
    }

    val categorySubjects = remember(categoryOverride, appState, subjectOverride) {
        val defaults = NormalizationEngine.SUBJECT_CATEGORIES[categoryOverride].orEmpty()
        val extra = NormalizationEngine.getKnownSubjects(appState).filter { subj ->
            NormalizationEngine.inferSubjectCategory(subj, appState) == categoryOverride
        }
        val combined = (defaults + extra).distinctBy { it.lowercase() }.ifEmpty { NormalizationEngine.DEFAULT_SUBJECTS_FLAT }
        if (subjectOverride.isNotBlank() && combined.none { it.equals(subjectOverride, ignoreCase = true) }) {
            combined + subjectOverride
        } else {
            combined
        }
    }

    val jsonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Unable to read selected file.")
            }.onSuccess { text ->
                fileError = ""
                rawJson = text
            }.onFailure { err ->
                fileError = err.message ?: "Failed to read JSON file."
            }
        }
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Import Mock Test JSON", fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
                    Text(
                        "SCQ, MSQ, Numerical & Offline LaTeX Math",
                        fontSize = 11.5.sp,
                        color = CortexColors.TextMuted
                    )
                }
                CompactCopyPromptButton(label = "Copy Prompt")
            }

            // Quick Paste / Load File / Clear Toolbar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(CortexColors.PrimaryLight)
                        .border(1.dp, CortexColors.PrimaryBorder, RoundedCornerShape(9.dp))
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (clipText.isNotBlank()) {
                                fileError = ""
                                rawJson = clipText
                            } else {
                                fileError = "Clipboard is empty."
                            }
                        }
                        .padding(vertical = 9.dp, horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = CortexColors.PrimaryText, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Paste Clipboard", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.PrimaryText)
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(CortexColors.Surface2)
                        .border(1.dp, CortexColors.BorderStrong, RoundedCornerShape(9.dp))
                        .clickable {
                            jsonFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }
                        .padding(vertical = 9.dp, horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = CortexColors.TextSecondary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Load .json File", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextSecondary)
                }
            }

            OutlinedTextField(
                value = rawJson,
                onValueChange = {
                    rawJson = it
                    fileError = ""
                },
                label = { Text("Paste Gemini JSON output here", fontSize = 12.sp) },
                placeholder = { Text("{ \"title\": \"...\", \"questions\": [ ... ] }", fontSize = 12.sp, color = CortexColors.TextLight) },
                minLines = 5,
                maxLines = 9,
                colors = cortexTextFieldColors(),
                shape = RoundedCornerShape(11.dp),
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = MonoFontFamily,
                    fontSize = 11.5.sp,
                    color = CortexColors.Text
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (rawJson.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "Clear JSON",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CortexColors.DangerText,
                        modifier = Modifier
                            .clickable { rawJson = ""; fileError = "" }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (fileError.isNotEmpty()) {
                Text(fileError, fontSize = 12.sp, color = CortexColors.DangerText, fontWeight = FontWeight.SemiBold)
            }

            // Live Parse Status & Editable Test Metadata
            parseResult?.exceptionOrNull()?.let { err ->
                CortexCard(border = CortexColors.DangerBorder, bg = CortexColors.DangerBg, padding = PaddingValues(12.dp)) {
                    Text("Invalid JSON Format", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.DangerText)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = err.message ?: "Could not parse mock test JSON.",
                        fontSize = 11.5.sp,
                        color = CortexColors.TextSecondary,
                        lineHeight = 17.sp
                    )
                }
            }

            if (parsedTest != null) {
                CortexCard(border = CortexColors.SuccessBorder, bg = CortexColors.Surface2, padding = PaddingValues(12.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CortexTag("VALID • ${parsedTest.questions.size} QUESTIONS", TagStyle.SUCCESS)
                        if (parsedTest.scqCount > 0) CortexTag("${parsedTest.scqCount} SCQ", TagStyle.PRIMARY)
                        if (parsedTest.msqCount > 0) CortexTag("${parsedTest.msqCount} MSQ", TagStyle.OLYMPIAD)
                        if (parsedTest.numericalCount > 0) CortexTag("${parsedTest.numericalCount} NUMERICAL", TagStyle.FOUNDATION)
                        CortexTag("Max ${ExamReadinessEngine.formatScoreNum(parsedTest.totalMaxMarks)} Marks", TagStyle.NEUTRAL)
                    }
                    parsedPreview.warnings.forEach { w ->
                        Spacer(Modifier.height(4.dp))
                        Text("Note: $w", fontSize = 11.sp, color = CortexColors.WarningText)
                    }
                }

                CortexOutlinedField(
                    value = titleOverride,
                    onValueChange = { titleOverride = it },
                    label = "Mock Test Title",
                    placeholder = "e.g., NSEJS Physics & Math Mock 1"
                )

                // Category Selector Chips
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("SCHOOL", "OLYMPIAD", "FOUNDATION").forEach { cat ->
                        val active = categoryOverride == cat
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
                                    categoryOverride = cat
                                    val defaults = NormalizationEngine.SUBJECT_CATEGORIES[cat].orEmpty()
                                    if (defaults.isNotEmpty() && defaults.none { it.equals(subjectOverride, ignoreCase = true) }) {
                                        subjectOverride = defaults.first()
                                    }
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(cat, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (active) accent else CortexColors.TextMuted)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CortexDropdownSelector(
                        label = "PRIMARY SUBJECT",
                        options = categorySubjects,
                        selected = subjectOverride,
                        onSelect = { subjectOverride = it },
                        modifier = Modifier.weight(1.45f)
                    )
                    OutlinedTextField(
                        value = durationOverrideStr,
                        onValueChange = { durationOverrideStr = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Time (min)", fontSize = 11.5.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = cortexTextFieldColors(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(0.85f)
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.8f).height(44.dp),
                    border = BorderStroke(1.dp, CortexColors.BorderStrong),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Text(
                        "Cancel",
                        color = CortexColors.TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (parsedTest != null) {
                    val buildFinalTest = {
                        val dur = (durationOverrideStr.toIntOrNull() ?: parsedTest.durationMin).coerceIn(1, 360)
                        parsedTest.copy(
                            title = titleOverride.trim().ifEmpty { parsedTest.title },
                            category = categoryOverride,
                            subject = subjectOverride.trim().ifEmpty { parsedTest.subject },
                            durationMin = dur
                        )
                    }
                    OutlinedButton(
                        onClick = { onSaveMockTest(buildFinalTest(), false) },
                        modifier = Modifier.weight(0.95f).height(44.dp),
                        border = BorderStroke(1.dp, CortexColors.PrimaryBorder),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        shape = RoundedCornerShape(11.dp)
                    ) {
                        Text(
                            "Save Only",
                            color = CortexColors.PrimaryText,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Button(
                        onClick = { onSaveMockTest(buildFinalTest(), true) },
                        modifier = Modifier.weight(1.25f).height(44.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        shape = RoundedCornerShape(11.dp)
                    ) {
                        Text(
                            "Save & Start",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
