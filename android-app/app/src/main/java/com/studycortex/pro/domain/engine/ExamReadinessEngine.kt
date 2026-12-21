package com.studycortex.pro.domain.engine

import com.studycortex.pro.domain.model.AppStateSnapshot
import com.studycortex.pro.domain.model.ExamItem
import com.studycortex.pro.domain.model.SyllabusTopic
import com.studycortex.pro.domain.model.TestRecord
import java.time.LocalDate
import java.util.Locale
import kotlin.math.round

object ExamReadinessEngine {

    val EXAM_PRIORITY_RANK: Map<String, Int> = mapOf(
        "High" to 3,
        "Medium" to 2,
        "Low" to 1
    )

    data class ExamReadiness(
        val trackedCount: Int,
        val readyCount: Int,
        val prepScore: Int?,
        val weakTopics: List<String>,
        val source: String
    )

    data class RankedExam(
        val exam: ExamItem,
        val days: Int,
        val priorityRank: Int,
        val invalidDate: Boolean
    )

    data class ExamPartition(
        val upcoming: List<RankedExam>,
        val past: List<RankedExam>
    )

    data class TestPreview(
        val visible: Boolean = false,
        val isError: Boolean = false,
        val message: String = "",
        val scorePercent: Int = 0,
        val questionAccuracyPercent: Int? = null
    )

    private val NON_NEG_INT_REGEX = Regex("^\\d+$")

    fun findExamSyllabusTopicMatch(
        topicLower: String,
        examSubjLowerSet: Set<String>,
        syllabus: List<SyllabusTopic>
    ): SyllabusTopic? {
        val exactMatch = syllabus.firstOrNull { x ->
            NormalizationEngine.normalizeWhitespace(x.topic).lowercase(Locale.ROOT) == topicLower &&
                x.subject.isNotBlank() &&
                NormalizationEngine.normalizeWhitespace(x.subject).lowercase(Locale.ROOT) in examSubjLowerSet
        }
        if (exactMatch != null) return exactMatch
        if (examSubjLowerSet.isEmpty()) {
            return syllabus.firstOrNull {
                NormalizationEngine.normalizeWhitespace(it.topic).lowercase(Locale.ROOT) == topicLower
            }
        }
        val canonicalSubjSet = NormalizationEngine.DEFAULT_SUBJECTS_FLAT
            .map { it.lowercase(Locale.ROOT) }
            .toMutableSet()
        syllabus.forEach {
            if (it.subject.isNotBlank()) {
                canonicalSubjSet.add(NormalizationEngine.normalizeWhitespace(it.subject).lowercase(Locale.ROOT))
            }
        }
        val hasCanonicalSubj = examSubjLowerSet.any { it in canonicalSubjSet }
        if (hasCanonicalSubj) return null
        return syllabus.firstOrNull {
            NormalizationEngine.normalizeWhitespace(it.topic).lowercase(Locale.ROOT) == topicLower
        }
    }

    private fun scoreSyllabusItem(item: SyllabusTopic): Int {
        val cLvl = item.conceptLevel
        val pLvl = item.problemLevel
        return when {
            pLvl == 0 && cLvl > 0.0 -> round((cLvl / 5.0) * 75.0).toInt()
            cLvl == 0.0 && pLvl > 0 -> pLvl
            cLvl > 0.0 || pLvl > 0 -> round((cLvl / 5.0) * 40.0 + pLvl * 0.6).toInt()
            else -> 0
        }
    }

    fun computeExamReadiness(
        exam: ExamItem,
        syllabus: List<SyllabusTopic>,
        stateForNormalization: AppStateSnapshot? = null
    ): ExamReadiness {
        val subjList = exam.subjects.split(',')
            .map { NormalizationEngine.normalizeSubjectName(it, stateForNormalization) }
            .filter { it.isNotEmpty() && !it.equals("general", ignoreCase = true) }
        val examSubjLowerSet = subjList.map { it.lowercase(Locale.ROOT) }.toSet()
        val explicitTopics = NormalizationEngine.normalizeTopicList(exam.syllabus)

        val weakTopics = mutableListOf<String>()
        var readyCount = 0
        var totalReadiness = 0

        if (explicitTopics.isNotEmpty()) {
            for (tp in explicitTopics) {
                val sItem = findExamSyllabusTopicMatch(tp.lowercase(Locale.ROOT), examSubjLowerSet, syllabus)
                if (sItem != null) {
                    val r = scoreSyllabusItem(sItem)
                    totalReadiness += r
                    if (r >= 60) readyCount++ else weakTopics.add(tp)
                } else {
                    weakTopics.add(tp)
                }
            }
            return ExamReadiness(
                trackedCount = explicitTopics.size,
                readyCount = readyCount,
                prepScore = round(totalReadiness.toDouble() / explicitTopics.size).toInt(),
                weakTopics = weakTopics,
                source = "explicit"
            )
        }

        if (examSubjLowerSet.isNotEmpty()) {
            val subjItems = syllabus.filter {
                it.subject.isNotBlank() &&
                    NormalizationEngine.normalizeWhitespace(it.subject).lowercase(Locale.ROOT) in examSubjLowerSet
            }
            if (subjItems.isNotEmpty()) {
                for (sItem in subjItems) {
                    val r = scoreSyllabusItem(sItem)
                    totalReadiness += r
                    if (r >= 60) readyCount++ else weakTopics.add(NormalizationEngine.normalizeWhitespace(sItem.topic))
                }
                return ExamReadiness(
                    trackedCount = subjItems.size,
                    readyCount = readyCount,
                    prepScore = round(totalReadiness.toDouble() / subjItems.size).toInt(),
                    weakTopics = weakTopics,
                    source = "subject"
                )
            }
        }

        return ExamReadiness(
            trackedCount = 0,
            readyCount = 0,
            prepScore = null,
            weakTopics = emptyList(),
            source = "none"
        )
    }

    fun isExamResultLogged(
        exam: ExamItem,
        tests: List<TestRecord>,
        stateForNormalization: AppStateSnapshot? = null
    ): Boolean {
        val exName = NormalizationEngine.normalizeWhitespace(exam.name).lowercase(Locale.ROOT)
        val exDate = NormalizationEngine.normalizeDateStr(exam.date).ifEmpty { exam.date }
        val exSubjSet = exam.subjects.split(',')
            .map { NormalizationEngine.normalizeSubjectName(it, stateForNormalization).lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() && it != "general" }
            .toSet()

        return tests.any { t ->
            val tName = NormalizationEngine.normalizeWhitespace(t.name).lowercase(Locale.ROOT)
            val tDate = NormalizationEngine.normalizeDateStr(t.date).ifEmpty { t.date }
            val tSubj = NormalizationEngine.normalizeSubjectName(t.subject, stateForNormalization).lowercase(Locale.ROOT)
            (exName.isNotEmpty() && tName == exName && exDate.isNotEmpty() && tDate == exDate) ||
                (exName.isNotEmpty() && tName == exName && (exSubjSet.isEmpty() || tSubj in exSubjSet) &&
                    (exDate.isEmpty() || tDate.isEmpty() || tDate >= exDate))
        }
    }

    fun partitionExams(exams: List<ExamItem>, today: LocalDate = LocalDate.now()): ExamPartition {
        val mapped = exams.map { e ->
            val normD = NormalizationEngine.normalizeDateStr(e.date)
            val invalid = normD.isEmpty()
            RankedExam(
                exam = e,
                days = if (invalid) 99999 else NormalizationEngine.getDaysDifference(normD, today),
                priorityRank = EXAM_PRIORITY_RANK[e.priority] ?: 2,
                invalidDate = invalid
            )
        }
        val upcoming = mapped
            .filter { it.days >= 0 }
            .sortedWith(
                compareBy<RankedExam> { it.days }
                    .thenByDescending { it.priorityRank }
                    .thenBy { NormalizationEngine.normalizeWhitespace(it.exam.name) }
            )
        val past = mapped
            .filter { !it.invalidDate && it.days < 0 }
            .sortedWith(
                compareByDescending<RankedExam> { it.days }
                    .thenByDescending { it.priorityRank }
            )
        return ExamPartition(upcoming, past)
    }

    fun validateTestPreview(
        rawMax: String,
        rawObt: String,
        rawAtt: String,
        rawCor: String
    ): TestPreview {
        val maxM = rawMax.trim().toDoubleOrNull()
        val obtM = rawObt.trim().toDoubleOrNull()
        if (maxM == null || !maxM.isFinite() || maxM <= 0.0 || obtM == null || !obtM.isFinite() || obtM < 0.0) {
            return TestPreview(visible = false)
        }
        if (obtM > maxM) {
            return TestPreview(
                visible = true,
                isError = true,
                message = "Obtained marks (${formatScoreNum(obtM)}) exceed Max Marks (${formatScoreNum(maxM)})."
            )
        }
        val attTrim = rawAtt.trim()
        val corTrim = rawCor.trim()
        if ((attTrim.isNotEmpty() && !NON_NEG_INT_REGEX.matches(attTrim)) ||
            (corTrim.isNotEmpty() && !NON_NEG_INT_REGEX.matches(corTrim))
        ) {
            return TestPreview(
                visible = true,
                isError = true,
                message = "Question counts must be whole non-negative numbers."
            )
        }
        val qAtt = if (attTrim.isEmpty()) 0 else attTrim.toInt()
        val qCor = if (corTrim.isEmpty()) 0 else corTrim.toInt()
        if (qCor > qAtt) {
            return TestPreview(
                visible = true,
                isError = true,
                message = "Correct questions ($qCor) exceed Attempted ($qAtt)."
            )
        }
        val pct = round((obtM / maxM) * 100.0).toInt()
        val qAcc = if (qAtt > 0) round((qCor.toDouble() / qAtt) * 100.0).toInt() else null
        val accSuffix = if (qAcc != null) " • Question Accuracy: $qAcc%" else ""
        return TestPreview(
            visible = true,
            isError = false,
            message = "Score: $pct% (${formatScoreNum(obtM)}/${formatScoreNum(maxM)})$accSuffix",
            scorePercent = pct,
            questionAccuracyPercent = qAcc
        )
    }

    fun formatScoreNum(v: Double): String {
        val rounded = round(v * 100.0) / 100.0
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
    }
}
