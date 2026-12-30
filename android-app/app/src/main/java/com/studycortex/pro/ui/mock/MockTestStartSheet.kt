package com.studycortex.pro.ui.mock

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.model.MockRunModes
import com.studycortex.pro.domain.model.MockTest
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.components.categoryTagStyle
import com.studycortex.pro.ui.components.cortexTextFieldColors
import com.studycortex.pro.ui.theme.CortexColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MockTestStartSheet(
    mockTest: MockTest,
    initialMode: String = MockRunModes.EXAM,
    onDismiss: () -> Unit,
    onLaunch: (mode: String, durationMin: Int, shuffleQuestions: Boolean) -> Unit
) {
    var selectedMode by remember(mockTest.id, initialMode) {
        mutableStateOf(if (initialMode == MockRunModes.PRACTICE) MockRunModes.PRACTICE else MockRunModes.EXAM)
    }
    var durationStr by remember(mockTest.id) { mutableStateOf(mockTest.durationMin.toString()) }
    var shuffleQuestions by remember(mockTest.id) { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CortexTag(mockTest.subject, categoryTagStyle(mockTest.category))
                if (mockTest.scqCount > 0) CortexTag("${mockTest.scqCount} SCQ", TagStyle.PRIMARY)
                if (mockTest.msqCount > 0) CortexTag("${mockTest.msqCount} MSQ", TagStyle.OLYMPIAD)
                if (mockTest.numericalCount > 0) CortexTag("${mockTest.numericalCount} NUMERICAL", TagStyle.FOUNDATION)
                CortexTag("Max ${ExamReadinessEngine.formatScoreNum(mockTest.totalMaxMarks)} Marks", TagStyle.SUCCESS)
            }

            Text(mockTest.title, fontSize = 17.5.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)

            if (mockTest.instructions.isNotBlank()) {
                CortexCard(bg = CortexColors.BgSubtle, padding = PaddingValues(11.dp)) {
                    Text("MARKING & INSTRUCTIONS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
                    Spacer(Modifier.height(3.dp))
                    Text(mockTest.instructions, fontSize = 12.sp, color = CortexColors.TextSecondary, lineHeight = 17.sp)
                }
            }

            Text("CHOOSE TEST MODE", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.TextMuted, letterSpacing = 0.6.sp)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeOptionCard(
                    title = "Exam Mode",
                    subtitle = "Timed CBT countdown, palette grid & auto-submit. Results revealed at end.",
                    selected = selectedMode == MockRunModes.EXAM,
                    accent = CortexColors.Primary,
                    onClick = { selectedMode = MockRunModes.EXAM },
                    modifier = Modifier.weight(1f)
                )
                ModeOptionCard(
                    title = "Practice Mode",
                    subtitle = "Check each answer live with instant step-by-step LaTeX explanation.",
                    selected = selectedMode == MockRunModes.PRACTICE,
                    accent = CortexColors.Success,
                    onClick = { selectedMode = MockRunModes.PRACTICE },
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedMode == MockRunModes.EXAM) {
                OutlinedTextField(
                    value = durationStr,
                    onValueChange = { durationStr = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("Countdown Duration (minutes)", fontSize = 12.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = cortexTextFieldColors(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CortexColors.Surface2)
                    .clickable { shuffleQuestions = !shuffleQuestions }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = shuffleQuestions,
                    onCheckedChange = { shuffleQuestions = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = CortexColors.Primary,
                        uncheckedColor = CortexColors.BorderStrong
                    )
                )
                Text(
                    text = "Shuffle question order for this attempt",
                    fontSize = 12.5.sp,
                    color = CortexColors.TextSecondary
                )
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
                        val dur = (durationStr.toIntOrNull() ?: mockTest.durationMin).coerceIn(1, 360)
                        onLaunch(selectedMode, dur, shuffleQuestions)
                    },
                    modifier = Modifier.weight(1.45f).height(46.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedMode == MockRunModes.EXAM) CortexColors.Primary else CortexColors.Success
                    ),
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Text(
                        text = if (selectedMode == MockRunModes.EXAM) "Start Timed Exam" else "Start Practice",
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selectedMode == MockRunModes.EXAM) Color.White else CortexColors.Bg
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else CortexColors.Surface2)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else CortexColors.Border,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = title,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (selected) accent else CortexColors.Text
        )
        Text(
            text = subtitle,
            fontSize = 11.sp,
            color = CortexColors.TextSecondary,
            lineHeight = 16.sp
        )
    }
}
