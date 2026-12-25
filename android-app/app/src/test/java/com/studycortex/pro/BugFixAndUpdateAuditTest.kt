package com.studycortex.pro

import com.studycortex.pro.data.backup.BackupJsonCodec
import com.studycortex.pro.data.backup.BackupVaultManager
import com.studycortex.pro.data.update.AppUpdateManager
import com.studycortex.pro.data.update.ReleaseCheckOutcome
import com.studycortex.pro.domain.engine.MasteryEngine
import com.studycortex.pro.domain.engine.NormalizationEngine
import com.studycortex.pro.domain.engine.SmartPlanEngine
import com.studycortex.pro.domain.model.AppSettings
import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.BacklogItem
import com.studycortex.pro.domain.model.DoubtItem
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.GoalItem
import com.studycortex.pro.domain.model.MistakeEntry
import com.studycortex.pro.domain.model.PlannedSession
import com.studycortex.pro.domain.model.ProblemLog
import com.studycortex.pro.domain.model.ResetMode
import com.studycortex.pro.domain.model.RevisionItem
import com.studycortex.pro.domain.model.SkippedTodayState
import com.studycortex.pro.domain.model.StudySession
import com.studycortex.pro.domain.model.SyllabusTopic
import com.studycortex.pro.domain.model.TestRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BugFixAndUpdateAuditTest {

    @Test
    fun `active planned task is not hidden behind completed row for same topic`() {
        val state = AppStateSnapshot(
            plannedSessions = listOf(
                PlannedSession(
                    id = "plan_old",
                    date = "2026-12-23",
                    subject = "Physics",
                    topic = "Kinematics",
                    dur = 30,
                    status = "COMPLETED"
                ),
                PlannedSession(
                    id = "plan_new",
                    date = "2026-12-23",
                    subject = "Physics",
                    topic = "Kinematics",
                    dur = 45,
                    status = "PLANNED"
                )
            )
        )
        val plan = SmartPlanEngine.buildDailyPlan(state, "2026-12-23", "2026-12-23")
        assertEquals(1, plan.size)
        assertEquals("plan_new", plan[0].planId)
        assertFalse(plan[0].completed)
    }

    @Test
    fun `newly planned task stays actionable even if same topic was studied earlier today`() {
        val state = AppStateSnapshot(
            sessions = listOf(
                StudySession(
                    id = "ses_1",
                    date = "2026-12-23",
                    subject = "Mathematics",
                    topic = "Quadratic Equations",
                    actualMin = 40,
                    understanding = 4
                )
            ),
            plannedSessions = listOf(
                PlannedSession(
                    id = "plan_followup",
                    date = "2026-12-23",
                    subject = "Mathematics",
                    topic = "Quadratic Equations",
                    dur = 45,
                    type = "Practice",
                    status = "PLANNED"
                )
            )
        )
        val plan = SmartPlanEngine.buildDailyPlan(state, "2026-12-23", "2026-12-23")
        assertEquals(1, plan.size)
        assertEquals("plan_followup", plan[0].planId)
        assertFalse(plan[0].completed)
    }

    @Test
    fun `unpadded legacy dates match normalized selected date in daily plan`() {
        val state = AppStateSnapshot(
            plannedSessions = listOf(
                PlannedSession(
                    id = "plan_unpadded",
                    date = "2026-12-5",
                    subject = "Chemistry",
                    topic = "Mole Concept",
                    dur = 50,
                    status = "PLANNED"
                )
            )
        )
        val plan = SmartPlanEngine.buildDailyPlan(state, "2026-12-05", "2026-12-05")
        assertEquals(1, plan.size)
        assertEquals("Mole Concept", plan[0].topic)
    }

    @Test
    fun `clearing skippedToday key makes re-planned task visible in daily plan`() {
        val key = NormalizationEngine.makeTopicKey("Physics", "Optics")
        val skippedState = AppStateSnapshot(
            plannedSessions = listOf(
                PlannedSession(id = "plan_1", date = "2026-12-23", subject = "Physics", topic = "Optics")
            ),
            skippedToday = SkippedTodayState(date = "2026-12-23", keys = listOf(key))
        )
        assertTrue(SmartPlanEngine.buildDailyPlan(skippedState, "2026-12-23", "2026-12-23").isEmpty())

        val unskippedState = skippedState.copy(
            skippedToday = skippedState.skippedToday.copy(keys = emptyList())
        )
        val plan = SmartPlanEngine.buildDailyPlan(unskippedState, "2026-12-23", "2026-12-23")
        assertEquals(1, plan.size)
        assertEquals("Optics", plan[0].topic)
    }

    @Test
    fun `recomputeLastStudied clears phantom date when all activity is deleted`() {
        val syllabus = listOf(
            SyllabusTopic(
                id = "s1",
                subject = "Physics",
                topic = "Waves",
                status = "LEARNING",
                conceptLevel = 4.0,
                problemLevel = 80,
                lastStudied = "2026-12-20"
            )
        )
        val updated = MasteryEngine.updateTopicMastery(
            syllabus = syllabus,
            sessions = emptyList(),
            problems = emptyList(),
            revisions = emptyList(),
            tests = emptyList(),
            subject = "Physics",
            topic = "Waves",
            resetMode = ResetMode.SESSION
        )
        assertEquals("", updated[0].lastStudied)
        assertEquals("NOT STARTED", updated[0].status)
        assertEquals(0.0, updated[0].conceptLevel, 0.001)
        assertEquals(0, updated[0].problemLevel)
    }

    @Test
    fun `backup codec round-trips all 11 collections including plannedSessions and backlog`() {
        val original = AppStateSnapshot(
            settings = AppSettings(dailyGoalMinutes = 300),
            syllabus = listOf(SyllabusTopic("s1", "SCHOOL", "Physics", "Motion", "Kinematics", "LEARNING", 4.0, 75, "2026-12-20")),
            sessions = listOf(StudySession("ses1", "2026-12-20", "SCHOOL", "Physics", "Motion", "Kinematics", "New learning", 45, 50, 4, 10, 8, 1, "Good")),
            plannedSessions = listOf(PlannedSession("plan1", "2026-12-23", "SCHOOL", "Physics", "Motion", "Projectiles", 45, "Practice", "PLANNED")),
            problems = listOf(ProblemLog("p1", "2026-12-20", "Irodov 1.1", "Physics", "Kinematics", "Hard", "A", 10)),
            revisions = listOf(RevisionItem("r1", "Physics", "Kinematics", "R1", "2026-12-24", "DUE", "", 0)),
            mistakes = listOf(MistakeEntry("m1", "2026-12-20", "Physics", "Kinematics", "Q3", "Silly", "Wrong sign", "Keep +x up")),
            doubts = listOf(DoubtItem("d1", "2026-12-20", "Physics", "Kinematics", "Relative velocity frame?", "HIGH", "OPEN")),
            backlog = listOf(BacklogItem("b1", "2026-12-19", "Math", "Sets", "SCHOOL", "Algebra")),
            tests = listOf(TestRecord("t1", "Unit 1", "Physics", "2026-12-21", 40.0, 32.0, 20, 16, "Graphs")),
            exams = listOf(ExamItem("ex1", "Mid Term", "2027-01-10", "Physics", listOf("Kinematics", "Projectiles"), "High")),
            goals = listOf(GoalItem("g1", "Complete Mechanics", "WEEKLY", 60, "2026-12-31", "Active"))
        )
        assertEquals(11, BackupVaultManager.countSnapshotRecords(original))
        val encoded = BackupJsonCodec.encode(original)
        val decoded = BackupJsonCodec.decodeLenient(encoded)
        assertEquals(1, decoded.plannedSessions.size)
        assertEquals("Projectiles", decoded.plannedSessions[0].topic)
        assertEquals(1, decoded.backlog.size)
        assertEquals("Sets", decoded.backlog[0].topic)
        assertEquals(1, decoded.exams.size)
        assertEquals(listOf("Kinematics", "Projectiles"), decoded.exams[0].syllabus)
        assertEquals(300, decoded.settings.dailyGoalMinutes)
    }

    @Test
    fun `app update manager compares semver tags accurately`() {
        assertTrue(AppUpdateManager.isNewerVersion("1.0.0", "v1.1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("1.2.0", "v1.10.0"))
        assertTrue(AppUpdateManager.isNewerVersion("1.1.0-rc1", "1.1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.1.0", "v1.1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.2.0", "v1.1.9"))
        assertFalse(AppUpdateManager.isNewerVersion("1.1.0", "v1.1.0-beta1"))
    }

    @Test
    fun `app update manager parses github latest release json with apk metadata`() {
        val sampleJson = """
            {
              "tag_name": "v1.1.0",
              "name": "StudyCORTEX Pro v1.1.0",
              "body": "Bug fixes and built-in updater",
              "html_url": "https://github.com/diyari-code/studyCORTEX/releases/tag/v1.1.0",
              "draft": false,
              "assets": [
                {
                  "name": "StudyCORTEX-Pro-v1.1.0.apk",
                  "size": 2500123,
                  "digest": "sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                  "browser_download_url": "https://github.com/diyari-code/studyCORTEX/releases/download/v1.1.0/StudyCORTEX-Pro-v1.1.0.apk"
                }
              ]
            }
        """.trimIndent()
        val outcome = AppUpdateManager.parseReleaseJson(sampleJson, "1.0.0")
        assertTrue(outcome is ReleaseCheckOutcome.UpdateAvailable)
        val rel = (outcome as ReleaseCheckOutcome.UpdateAvailable).release
        assertEquals("v1.1.0", rel.tagName)
        assertEquals("1.1.0", rel.versionName)
        assertEquals("StudyCORTEX-Pro-v1.1.0.apk", rel.apkName)
        assertEquals(2500123L, rel.apkSizeBytes)
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", rel.sha256Digest)

        val same = AppUpdateManager.parseReleaseJson(sampleJson, "1.1.0")
        assertTrue(same is ReleaseCheckOutcome.UpToDate)
    }

    @Test
    fun `app update manager parses github expanded_assets html accurately`() {
        val sampleHtml = """
            <ul>
              <li class="Box-row">
                <a href="/diyari-code/studyCORTEX/releases/download/v1.3.0/StudyCORTEX-Pro-v1.3.0.apk" rel="nofollow">
                  <span>StudyCORTEX-Pro-v1.3.0.apk</span>
                </a>
                <span class="Truncate-text">sha256:9b2c530716920b828a373d282722cbf49bd465ecedfa7062a0804116d2cd4df0</span>
                <relative-time datetime="2026-12-25T01:15:00Z">2026-12-25</relative-time>
              </li>
            </ul>
        """.trimIndent()
        val parsed = AppUpdateManager.parseExpandedAssetsHtml(sampleHtml, "v1.3.0")
        assertTrue(parsed != null)
        assertEquals("StudyCORTEX-Pro-v1.3.0.apk", parsed!!.apkName)
        assertEquals(
            "https://github.com/diyari-code/studyCORTEX/releases/download/v1.3.0/StudyCORTEX-Pro-v1.3.0.apk",
            parsed.apkDownloadUrl
        )
        assertEquals("9b2c530716920b828a373d282722cbf49bd465ecedfa7062a0804116d2cd4df0", parsed.sha256Digest)
        assertEquals("2026-12-25T01:15:00Z", parsed.publishedAt)
    }

    @Test
    fun `app update manager parses releases atom entry and cleans html notes`() {
        val sampleAtom = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <id>tag:github.com,2008:Repository/1433159600/v1.3.0</id>
                <link rel="alternate" type="text/html" href="https://github.com/diyari-code/studyCORTEX/releases/tag/v1.3.0"/>
                <title>StudyCORTEX Pro v1.3.0 — Auto-Updater Overhaul</title>
                <content type="html">&lt;h2&gt;StudyCORTEX Pro v1.3.0&lt;/h2&gt;&lt;h3&gt;What&#39;s New &amp;amp; Fixed&lt;/h3&gt;&lt;ul&gt;&lt;li&gt;&lt;strong&gt;Dual-source checker:&lt;/strong&gt; API + Web fallback&lt;/li&gt;&lt;li&gt;HTTP Range &lt;code&gt;resume&lt;/code&gt; support&lt;/li&gt;&lt;/ul&gt;&lt;h3&gt;How to Update&lt;/h3&gt;&lt;ul&gt;&lt;li&gt;Boilerplate&lt;/li&gt;&lt;/ul&gt;</content>
              </entry>
            </feed>
        """.trimIndent()
        assertEquals("v1.3.0", AppUpdateManager.parseLatestTagFromAtom(sampleAtom))
        val entry = AppUpdateManager.parseAtomEntryForTag(sampleAtom, "v1.3.0")
        assertTrue(entry != null)
        assertEquals("StudyCORTEX Pro v1.3.0 — Auto-Updater Overhaul", entry!!.title)
        val lines = AppUpdateManager.formatReleaseNotes(entry.rawContentHtml)
        assertTrue(lines.any { it.contains("Dual-source checker: API + Web fallback") })
        assertTrue(lines.any { it.contains("HTTP Range resume support") })
        assertFalse(lines.any { it.contains("Boilerplate") })
    }

    @Test
    fun `format release notes strips markdown markers and boilerplate section`() {
        val md = """
            ## StudyCORTEX Pro v1.3.0
            ### What's New & Fixed
            - **Added `Foundation Mathematics`:** Works across all tabs.
            - Fixed Android 11 status-bar overlap via [Sheet](https://example.com).
            ### How to Update (Keep 100% of Your Data)
            - Tap Settings and update.
        """.trimIndent()
        val lines = AppUpdateManager.formatReleaseNotes(md)
        assertEquals(
            listOf(
                "Added Foundation Mathematics: Works across all tabs.",
                "Fixed Android 11 status-bar overlap via Sheet."
            ),
            lines
        )
    }

    @Test
    fun `download progress formatters handle mb speed and eta cleanly`() {
        assertEquals("1.50 MB", com.studycortex.pro.data.update.DownloadProgress.formatMegabytes(1572864L))
        assertEquals("250 KB/s", com.studycortex.pro.data.update.DownloadProgress.formatSpeed(256000L))
        assertEquals("1.5 MB/s", com.studycortex.pro.data.update.DownloadProgress.formatSpeed(1572864L))
        assertEquals("~12s left", com.studycortex.pro.data.update.DownloadProgress.formatEta(12L))
        assertEquals("~1m 5s left", com.studycortex.pro.data.update.DownloadProgress.formatEta(65L))
        assertEquals("", com.studycortex.pro.data.update.DownloadProgress.formatEta(null))
    }

    @Test
    fun `app update manager detects v130 newer than v120`() {
        assertTrue(AppUpdateManager.isNewerVersion("1.2.0", "v1.3.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.3.0", "v1.2.0"))
    }
}
