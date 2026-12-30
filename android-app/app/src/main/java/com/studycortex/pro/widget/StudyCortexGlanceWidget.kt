package com.studycortex.pro.widget

import android.content.Context
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.studycortex.pro.MainActivity
import com.studycortex.pro.R
import com.studycortex.pro.StudyCortexApplication
import com.studycortex.pro.data.local.MockTestDatabase
import com.studycortex.pro.data.local.StudyCortexDatabase
import com.studycortex.pro.data.preferences.AppPreferencesDataStore
import com.studycortex.pro.data.repository.StudyCortexRepository
import com.studycortex.pro.domain.engine.ExamReadinessEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.engine.ReportAnalyticsEngine
import com.studycortex.pro.domain.model.AppStateSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class StudyCortexGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val today = LocalDate.now()
        val todayStr = NormalizationEngine.formatLocalDate(today)
        val snap = runCatching {
            val app = context.applicationContext as? StudyCortexApplication
            if (app != null) {
                app.repository.getSnapshot()
            } else {
                val repo = StudyCortexRepository(
                    database = StudyCortexDatabase.getInstance(context),
                    mockDatabase = MockTestDatabase.getInstance(context),
                    prefs = AppPreferencesDataStore(context)
                )
                repo.getSnapshot()
            }
        }.getOrDefault(AppStateSnapshot())

        val metrics = ReportAnalyticsEngine.computeHomeMetrics(snap, todayStr)
        val nextExam = ExamReadinessEngine.partitionExams(snap.exams, today).upcoming
            .firstOrNull { !it.invalidDate }
        val examReadiness = nextExam?.let {
            ExamReadinessEngine.computeExamReadiness(it.exam, snap.syllabus, snap)
        }
        val dueRevs = snap.revisions.count {
            it.status == "DUE" &&
                (NormalizationEngine.normalizeDateStr(it.scheduledDate).ifEmpty { it.scheduledDate }) <= todayStr
        }

        val textPrimary = ColorProvider(Color(0xFFF1F5F9))
        val textMuted = ColorProvider(Color(0xFF94A3B8))
        val accentBlue = ColorProvider(Color(0xFF60A5FA))
        val accentGreen = ColorProvider(Color(0xFF4ADE80))
        val accentRed = ColorProvider(Color(0xFFF87171))

        provideContent {
            val baseModifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.widget_bg_dark))
            val styledModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                baseModifier.cornerRadius(16.dp)
            } else {
                baseModifier
            }
            Column(
                modifier = styledModifier
                    .clickable(actionStartActivity<MainActivity>())
                    .padding(14.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Horizontal.Start,
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Text(
                        text = "StudyCORTEX Pro",
                        style = TextStyle(color = accentBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    )
                }
                Spacer(GlanceModifier.height(6.dp))

                if (nextExam != null) {
                    val daysTxt = when (nextExam.days) {
                        0 -> "TODAY"
                        1 -> "1d left"
                        else -> "${nextExam.days}d left"
                    }
                    val readyTxt = examReadiness?.prepScore?.let { " • $it% ready" } ?: ""
                    Text(
                        text = nextExam.exam.name,
                        style = TextStyle(color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Text(
                        text = "$daysTxt$readyTxt",
                        style = TextStyle(
                            color = if (nextExam.days <= 7) accentRed else textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                } else {
                    Text(
                        text = "No upcoming exams",
                        style = TextStyle(color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Text(
                        text = "Tap to plan your focus",
                        style = TextStyle(color = textMuted, fontSize = 11.sp)
                    )
                }

                Spacer(GlanceModifier.height(8.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Text(
                        text = "Goal: ${metrics.actualMinutes}m / ${metrics.dailyGoalMinutes}m (${metrics.goalPercent}%)",
                        style = TextStyle(
                            color = if (metrics.goalPercent >= 100) accentGreen else textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
                Text(
                    text = if (dueRevs > 0) "$dueRevs revision(s) due today" else "Revisions all caught up",
                    style = TextStyle(
                        color = if (dueRevs > 0) accentRed else accentGreen,
                        fontSize = 10.5.sp
                    )
                )
            }
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    StudyCortexGlanceWidget().updateAll(context.applicationContext)
                } catch (_: Exception) {
                    // Ignore when no widget instance is placed on launcher
                }
            }
        }
    }
}

class StudyCortexWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StudyCortexGlanceWidget()
}
