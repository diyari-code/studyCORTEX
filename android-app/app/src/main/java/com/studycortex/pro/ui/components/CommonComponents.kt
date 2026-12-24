package com.studycortex.pro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studycortex.pro.ui.theme.CortexColors

@Composable
fun CortexCard(
    modifier: Modifier = Modifier,
    bg: Color = CortexColors.CardBg,
    border: Color = CortexColors.Border,
    padding: PaddingValues = PaddingValues(14.dp),
    cornerRadius: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = bg,
        shape = RoundedCornerShape(cornerRadius),
        border = BorderStroke(1.dp, border)
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

enum class TagStyle {
    SCHOOL, OLYMPIAD, FOUNDATION, SUCCESS, WARNING, DANGER, NEUTRAL, PRIMARY
}

@Composable
fun CortexTag(
    text: String,
    style: TagStyle = TagStyle.NEUTRAL,
    modifier: Modifier = Modifier
) {
    val (bg, fg, brd) = when (style) {
        TagStyle.SCHOOL -> Triple(CortexColors.SchoolBg, CortexColors.School, CortexColors.SchoolBorder)
        TagStyle.OLYMPIAD -> Triple(CortexColors.OlympiadBg, CortexColors.Olympiad, CortexColors.OlympiadBorder)
        TagStyle.FOUNDATION -> Triple(CortexColors.FoundationBg, CortexColors.Foundation, CortexColors.FoundationBorder)
        TagStyle.SUCCESS -> Triple(CortexColors.SuccessBg, CortexColors.SuccessText, CortexColors.SuccessBorder)
        TagStyle.WARNING -> Triple(CortexColors.WarningBg, CortexColors.WarningText, CortexColors.WarningBorder)
        TagStyle.DANGER -> Triple(CortexColors.DangerBg, CortexColors.DangerText, CortexColors.DangerBorder)
        TagStyle.PRIMARY -> Triple(CortexColors.PrimaryLight, CortexColors.PrimaryText, CortexColors.PrimaryBorder)
        TagStyle.NEUTRAL -> Triple(CortexColors.Surface2, CortexColors.TextMuted, CortexColors.Border)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, brd, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun categoryTagStyle(category: String): TagStyle = when (category.uppercase()) {
    "OLYMPIAD" -> TagStyle.OLYMPIAD
    "FOUNDATION" -> TagStyle.FOUNDATION
    else -> TagStyle.SCHOOL
}

@Composable
fun CortexProgressBar(
    fraction: Float,
    color: Color,
    trackColor: Color = CortexColors.Surface3,
    height: Dp = 6.dp,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun CortexIconActionButton(
    isDanger: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isDanger) CortexColors.DangerBg else CortexColors.Surface2
    val brd = if (isDanger) CortexColors.DangerBorder else CortexColors.BorderStrong
    val fg = if (isDanger) CortexColors.DangerText else CortexColors.TextSecondary
    val icon = if (isDanger) Icons.Rounded.DeleteOutline else Icons.Rounded.Edit
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, brd, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = fg, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun CortexSegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CortexColors.Surface2)
            .border(1.dp, CortexColors.Border, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val active = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (active) CortexColors.Surface3 else Color.Transparent)
                    .border(1.dp, if (active) CortexColors.BorderStrong else Color.Transparent, RoundedCornerShape(8.dp))
                    .clickable { onSelect(idx) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 11.5.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (active) CortexColors.Text else CortexColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun cortexTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CortexColors.Primary,
    unfocusedBorderColor = CortexColors.BorderStrong,
    focusedContainerColor = CortexColors.BgSubtle,
    unfocusedContainerColor = CortexColors.BgSubtle,
    focusedTextColor = CortexColors.Text,
    unfocusedTextColor = CortexColors.Text,
    focusedLabelColor = CortexColors.PrimaryText,
    unfocusedLabelColor = CortexColors.TextMuted,
    cursorColor = CortexColors.Primary
)

@Composable
fun CortexDropdownSelector(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { anchorWidthPx = it.size.width }
                .clip(RoundedCornerShape(10.dp))
                .background(CortexColors.BgSubtle)
                .border(1.dp, CortexColors.BorderStrong, RoundedCornerShape(10.dp))
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, fontSize = 10.sp, color = CortexColors.TextMuted, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = selected.ifBlank { "Select..." },
                    fontSize = 13.5.sp,
                    color = CortexColors.Text,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = CortexColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = CortexColors.CardBg,
            modifier = if (anchorWidthPx > 0) {
                Modifier.widthIn(min = with(density) { anchorWidthPx.toDp() })
            } else {
                Modifier
            }
        ) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt, color = if (opt == selected) CortexColors.PrimaryText else CortexColors.Text, fontSize = 13.sp) },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopicChipPicker(
    title: String,
    candidates: List<String>,
    selectedLowerSet: Set<String>,
    maxItems: Int = 24,
    onToggle: (String) -> Unit
) {
    if (candidates.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(CortexColors.Surface2)
            .border(1.dp, CortexColors.Border, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Text(title, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.TextMuted)
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            candidates.take(maxItems.coerceAtLeast(1)).forEach { topic ->
                val isSelected = topic.lowercase() in selectedLowerSet
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) CortexColors.PrimaryLight else CortexColors.BgSubtle)
                        .border(1.dp, if (isSelected) CortexColors.PrimaryBorder else CortexColors.BorderStrong, CircleShape)
                        .clickable { onToggle(topic) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = topic,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) CortexColors.PrimaryText else CortexColors.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun CortexConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "Yes",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var handled by remember(title, message) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {
            if (!handled) {
                handled = true
                onDismiss()
            }
        },
        containerColor = CortexColors.CardBg,
        titleContentColor = CortexColors.Text,
        textContentColor = CortexColors.TextSecondary,
        title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = { Text(message, fontSize = 13.5.sp, lineHeight = 20.sp) },
        confirmButton = {
            Button(
                onClick = {
                    if (handled) return@Button
                    handled = true
                    onDismiss()
                    onConfirm()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) CortexColors.Danger else CortexColors.Primary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    if (handled) return@OutlinedButton
                    handled = true
                    onDismiss()
                },
                border = BorderStroke(1.dp, CortexColors.BorderStrong),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Cancel", color = CortexColors.TextSecondary)
            }
        }
    )
}

@Composable
fun CortexAlertDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CortexColors.CardBg,
        titleContentColor = CortexColors.Text,
        textContentColor = CortexColors.TextSecondary,
        title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = { Text(message, fontSize = 13.5.sp, lineHeight = 20.sp) },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = CortexColors.Primary),
                shape = RoundedCornerShape(10.dp)
            ) { Text("OK", fontWeight = FontWeight.Bold) }
        },
        dismissButton = if (secondaryActionLabel != null && onSecondaryAction != null) {
            {
                TextButton(onClick = {
                    onDismiss()
                    onSecondaryAction()
                }) { Text(secondaryActionLabel, color = CortexColors.PrimaryText, fontWeight = FontWeight.Bold) }
            }
        } else null
    )
}

@Composable
fun CortexOutlinedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        placeholder = if (placeholder.isNotEmpty()) { { Text(placeholder, color = CortexColors.TextLight, fontSize = 13.sp) } } else null,
        singleLine = singleLine,
        minLines = minLines,
        colors = cortexTextFieldColors(),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth()
    )
}
