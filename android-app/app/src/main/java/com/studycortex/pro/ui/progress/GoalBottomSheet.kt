package com.studycortex.pro.ui.progress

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.model.GoalItem
import com.studycortex.pro.ui.components.CortexDropdownSelector
import com.studycortex.pro.ui.components.CortexOutlinedField
import com.studycortex.pro.ui.state.GoalSheetState
import com.studycortex.pro.ui.theme.CortexColors
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalBottomSheet(
    sheetState: GoalSheetState,
    defaultDate: String,
    onDismiss: () -> Unit,
    onSave: (GoalItem) -> Unit
) {
    val context = LocalContext.current
    val editing = sheetState.editing
    var target by remember(sheetState) { mutableStateOf(editing?.target ?: "") }
    var level by remember(sheetState) { mutableStateOf(editing?.level ?: "WEEKLY") }
    var progress by remember(sheetState) { mutableIntStateOf(editing?.current ?: 0) }
    var deadline by remember(sheetState) { mutableStateOf(editing?.deadline ?: defaultDate) }
    var errorMsg by remember(sheetState) { mutableStateOf("") }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (editing != null) "Edit Goal" else "Add New Goal",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = CortexColors.Text
            )

            CortexOutlinedField(
                value = target,
                onValueChange = { target = it; errorMsg = "" },
                label = "Goal Target *",
                placeholder = "e.g., Finish Electrostatics PYQs"
            )

            CortexDropdownSelector(
                label = "GOAL LEVEL",
                options = listOf("DAILY", "WEEKLY", "MONTHLY", "EXAM"),
                selected = level,
                onSelect = { level = it }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CortexColors.BgSubtle)
                    .border(1.dp, CortexColors.BorderStrong, RoundedCornerShape(10.dp))
                    .clickable {
                        val cur = NormalizationEngine.parseLocalDate(deadline) ?: LocalDate.now()
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> deadline = NormalizationEngine.formatLocalDate(LocalDate.of(y, m + 1, d)) },
                            cur.year,
                            cur.monthValue - 1,
                            cur.dayOfMonth
                        ).show()
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text("DEADLINE DATE", fontSize = 10.sp, color = CortexColors.TextMuted, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(deadline.ifBlank { "Pick date..." }, fontSize = 13.5.sp, color = CortexColors.Text, fontWeight = FontWeight.Medium)
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("PROGRESS", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
                    Text("$progress%", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.PrimaryText)
                }
                Slider(
                    value = progress.toFloat(),
                    onValueChange = { progress = it.toInt().coerceIn(0, 100) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = CortexColors.PrimaryText,
                        activeTrackColor = CortexColors.Primary,
                        inactiveTrackColor = CortexColors.Surface3
                    )
                )
            }

            if (errorMsg.isNotEmpty()) {
                Text(errorMsg, fontSize = 12.sp, color = CortexColors.DangerText, fontWeight = FontWeight.SemiBold)
            }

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
                        val clean = target.trim()
                        if (clean.isEmpty()) {
                            errorMsg = "Please enter a goal target."
                            return@Button
                        }
                        onSave(
                            GoalItem(
                                id = editing?.id ?: NormalizationEngine.generateId("g"),
                                target = clean,
                                level = level,
                                current = progress.coerceIn(0, 100),
                                deadline = deadline,
                                status = if (progress >= 100) "Completed" else "Active"
                            )
                        )
                    },
                    modifier = Modifier.weight(1.4f).height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Text(if (editing != null) "Save Changes" else "Create Goal", color = Color.White, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
