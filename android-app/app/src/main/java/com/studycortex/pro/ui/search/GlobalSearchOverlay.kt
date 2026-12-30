package com.studycortex.pro.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.studycortex.pro.domain.engine.ReportAnalyticsEngine
import com.studycortex.pro.ui.components.CortexCard
import com.studycortex.pro.ui.components.CortexTag
import com.studycortex.pro.ui.components.TagStyle
import com.studycortex.pro.ui.components.cortexTextFieldColors
import com.studycortex.pro.ui.theme.CortexColors

@Composable
fun GlobalSearchOverlay(
    query: String,
    results: List<ReportAnalyticsEngine.SearchResultItem>,
    onQueryChange: (String) -> Unit,
    onSelectResult: (ReportAnalyticsEngine.SearchResultItem) -> Unit,
    onClose: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try { focusRequester.requestFocus() } catch (_: Exception) {}
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CortexColors.Bg)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CortexColors.BgSubtle)
                    .border(1.dp, CortexColors.Border)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close search", tint = CortexColors.TextSecondary)
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search topics, sessions, exams, tests, doubts...", fontSize = 12.5.sp, color = CortexColors.TextLight) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = CortexColors.PrimaryText, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = CortexColors.TextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    colors = cortexTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (query.trim().isEmpty()) {
                    item {
                        CortexCard(bg = CortexColors.BgSubtle) {
                            Text(
                                "Instant offline search across Topics, Study Sessions, Revisions, Problems, Tests, Exams, Mistakes, Doubts, and Goals.",
                                fontSize = 12.5.sp,
                                color = CortexColors.TextMuted,
                                lineHeight = 18.sp
                            )
                        }
                    }
                } else if (results.isEmpty()) {
                    item {
                        CortexCard(bg = CortexColors.BgSubtle) {
                            Text("No matches found for \"$query\".", fontSize = 13.sp, color = CortexColors.TextMuted)
                        }
                    }
                } else {
                    item {
                        Text(
                            "${results.size} RESULT(S)",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CortexColors.TextMuted,
                            letterSpacing = 0.7.sp
                        )
                    }
                    items(results, key = { "${it.category}_${it.id}" }) { item ->
                        val style = when (item.category) {
                            ReportAnalyticsEngine.SearchCategory.EXAM -> TagStyle.DANGER
                            ReportAnalyticsEngine.SearchCategory.TEST -> TagStyle.WARNING
                            ReportAnalyticsEngine.SearchCategory.MOCK_TEST -> TagStyle.FOUNDATION
                            ReportAnalyticsEngine.SearchCategory.REVISION -> TagStyle.WARNING
                            ReportAnalyticsEngine.SearchCategory.MISTAKE -> TagStyle.DANGER
                            ReportAnalyticsEngine.SearchCategory.DOUBT -> TagStyle.OLYMPIAD
                            ReportAnalyticsEngine.SearchCategory.GOAL -> TagStyle.SUCCESS
                            else -> TagStyle.PRIMARY
                        }
                        CortexCard(
                            modifier = Modifier.clickable { onSelectResult(item) },
                            padding = PaddingValues(12.dp)
                        ) {
                            CortexTag(item.category.name.replace('_', ' '), style)
                            Spacer(Modifier.height(5.dp))
                            Text(item.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = CortexColors.Text)
                            Text(item.subtitle, fontSize = 11.5.sp, color = CortexColors.TextMuted)
                        }
                    }
                }
            }
        }
    }
}
