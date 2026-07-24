package com.jpishimwe.yatta.data.metadata.match

import com.jpishimwe.yatta.data.metadata.TextNormalizer
import com.jpishimwe.yatta.model.SeriesMetadata
import kotlin.math.max
import kotlin.math.min

enum class ConfidenceBucket {
    High,
    Medium,
    Low,
}

data class ScoredResult(
    val metadata: SeriesMetadata,
    val score: Float,
    val matchedTitle: String,
    val confidence: ConfidenceBucket,
)

object MatchScorer {
    const val HIGH_THRESHOLD = 0.85f
    const val MEDIUM_THRESHOLD = 0.60f
    const val PRESELECT_MARGIN = 0.15f

    fun scoreCandidate(
        query: String,
        candidate: SeriesMetadata,
    ): ScoredResult {
        val foldedQuery = TextNormalizer.fold(query)
        if (foldedQuery.isBlank()) {
            return ScoredResult(candidate, 0f, candidate.title, ConfidenceBucket.Low)
        }

        val titlesToCompare = mutableListOf<String>()
        candidate.titles?.let { titleSet ->
            titlesToCompare.add(titleSet.canonical)
            titleSet.all.forEach { titlesToCompare.add(it.value) }
        } ?: run {
            titlesToCompare.add(candidate.title)
        }

        var bestScore = 0f
        var bestTitle = candidate.title

        for (rawTitle in titlesToCompare.distinct()) {
            val foldedTitle = TextNormalizer.fold(rawTitle)
            if (foldedTitle.isBlank()) continue

            val score = calculateSimilarity(foldedQuery, foldedTitle)
            if (score > bestScore) {
                bestScore = score
                bestTitle = rawTitle
            }
        }

        val confidence =
            when {
                bestScore >= HIGH_THRESHOLD -> ConfidenceBucket.High
                bestScore >= MEDIUM_THRESHOLD -> ConfidenceBucket.Medium
                else -> ConfidenceBucket.Low
            }

        return ScoredResult(
            metadata = candidate,
            score = bestScore,
            matchedTitle = bestTitle,
            confidence = confidence,
        )
    }

    fun scoreAndRank(
        query: String,
        candidates: List<SeriesMetadata>,
    ): Pair<List<ScoredResult>, String?> {
        val scored = candidates.map { scoreCandidate(query, it) }.sortedByDescending { it.score }
        if (scored.isEmpty()) return Pair(emptyList(), null)

        val top = scored.first()
        val runnerUpScore = scored.getOrNull(1)?.score ?: 0f

        val preselectedId =
            if (top.score >= HIGH_THRESHOLD && (top.score - runnerUpScore) >= PRESELECT_MARGIN) {
                top.metadata.id
            } else {
                null
            }

        return Pair(scored, preselectedId)
    }

    fun calculateSimilarity(
        s1: String,
        s2: String,
    ): Float {
        if (s1 == s2) return 1.0f

        val dice = diceSimilarity(s1, s2)
        val jw = jaroWinklerSimilarity(s1, s2)

        return max(dice, jw)
    }

    private fun diceSimilarity(
        s1: String,
        s2: String,
    ): Float {
        val tokens1 = s1.split(" ").filter { it.isNotBlank() }
        val tokens2 = s2.split(" ").filter { it.isNotBlank() }
        if (tokens1.isEmpty() || tokens2.isEmpty()) return 0f

        var matches = 0
        val copy2 = tokens2.toMutableList()
        for (t in tokens1) {
            if (copy2.remove(t)) {
                matches++
            }
        }
        return (2.0f * matches) / (tokens1.size + tokens2.size)
    }

    private fun jaroWinklerSimilarity(
        s1: String,
        s2: String,
    ): Float {
        val jaro = jaroDistance(s1, s2)
        if (jaro < 0.7f) return jaro

        var prefix = 0
        val maxPrefix = min(4, min(s1.length, s2.length))
        for (i in 0 until maxPrefix) {
            if (s1[i] == s2[i]) prefix++ else break
        }
        return jaro + prefix * 0.1f * (1.0f - jaro)
    }

    private fun jaroDistance(
        s1: String,
        s2: String,
    ): Float {
        val len1 = s1.length
        val len2 = s2.length
        if (len1 == 0 || len2 == 0) return 0f

        val matchDistance = max(0, max(len1, len2) / 2 - 1)
        val s1Matches = BooleanArray(len1)
        val s2Matches = BooleanArray(len2)

        var matches = 0
        for (i in 0 until len1) {
            val start = max(0, i - matchDistance)
            val end = min(len2 - 1, i + matchDistance)
            for (j in start..end) {
                if (s2Matches[j]) continue
                if (s1[i] != s2[j]) continue
                s1Matches[i] = true
                s2Matches[j] = true
                matches++
                break
            }
        }
        if (matches == 0) return 0f

        var transpositions = 0
        var k = 0
        for (i in 0 until len1) {
            if (!s1Matches[i]) continue
            while (!s2Matches[k]) k++
            if (s1[i] != s2[k]) transpositions++
            k++
        }

        val m = matches.toFloat()
        return (m / len1 + m / len2 + (m - transpositions / 2f) / m) / 3f
    }
}
