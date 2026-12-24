package com.studycortex.pro.ui.revision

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.theme.CortexColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RevisionEvalSheet(
    item: RevisionItem,
    onDismiss: () -> Unit,
    onSubmit: (understanding: Int, recall: String, explain: String) -> Unit
) {
    var understanding by remember(item.id) { mutableIntStateOf(4) }
    var recall by remember(item.id) { mutableStateOf("Yes") }
    var explain by remember(item.id) { mutableStateOf("Yes") }
    var submitted by remember(item.id) { mutableStateOf(false) }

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
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                CortexTag(item.stage, TagStyle.WARNING)
                CortexTag(item.subject, TagStyle.PRIMARY)
            }
            Text(item.topic, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = CortexColors.Text)
            Text(
                "Scheduled: ${item.scheduledDate}. Honest self-rating optimizes your R1 → R5 spaced repetition intervals.",
                fontSize = 12.sp,
                color = CortexColors.TextMuted,
                lineHeight = 17.sp
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("1. CONCEPTUAL UNDERSTANDING ($understanding/5)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { lvl ->
                        val active = understanding == lvl
                        val accent = when (lvl) {
                            1, 2 -> CortexColors.DangerText
                            3 -> CortexColors.WarningText
                            else -> CortexColors.SuccessText
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) accent.copy(alpha = 0.22f) else CortexColors.Surface2)
                                .border(1.dp, if (active) accent else CortexColors.Border, RoundedCornerShape(10.dp))
                                .clickable { understanding = lvl }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lvl.toString(), fontSize = 15.sp, fontWeight = FontWeight.Black, color = if (active) accent else CortexColors.TextSecondary)
                        }
                    }
                }
            }

            TripleChoiceRow("2. COULD YOU RECALL KEY CONCEPTS?", recall) { recall = it }
            TripleChoiceRow("3. COULD YOU EXPLAIN IT WITHOUT NOTES?", explain) { explain = it }

            val outcomeHint = when {
                understanding < 3 || recall == "No" || explain == "No" -> "Will reset to R1 (tomorrow) for reinforcement."
                recall == "Partially" && explain == "Partially" && understanding == 3 -> "Will repeat ${item.stage} at the same interval."
                else -> "Will advance to the next spaced-repetition stage!"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CortexColors.Surface2)
                    .border(1.dp, CortexColors.Border, RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                Text(outcomeHint, fontSize = 12.sp, color = CortexColors.TextSecondary, fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(2.dp))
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
                        if (submitted) return@Button
                        submitted = true
                        onSubmit(understanding, recall, explain)
                    },
                    enabled = !submitted,
                    modifier = Modifier.weight(1.4f).height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Success),
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Text(if (submitted) "Saving..." else "Complete Recall", color = CortexColors.Bg, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun TripleChoiceRow(label: String, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Yes", "Partially", "No").forEach { opt ->
                val active = selected == opt
                val accent = when (opt) {
                    "Yes" -> CortexColors.SuccessText
                    "Partially" -> CortexColors.WarningText
                    else -> CortexColors.DangerText
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) accent.copy(alpha = 0.2f) else CortexColors.Surface2)
                        .border(1.dp, if (active) accent else CortexColors.Border, RoundedCornerShape(10.dp))
                        .clickable { onSelect(opt) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(opt, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (active) accent else CortexColors.TextSecondary)
                }
            }
        }
    }
}
