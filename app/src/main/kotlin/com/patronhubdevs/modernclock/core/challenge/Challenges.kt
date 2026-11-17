package com.patronhubdevs.modernclock.core.challenge

import kotlin.random.Random

enum class ChallengeType { NONE, MATH, TYPING, QR;
    companion object { fun parse(s: String) = entries.firstOrNull { it.name == s } ?: NONE }
}

data class MathProblem(val text: String, val answer: Int)

/**
 * Dismiss challenges. [level] starts at 1 and the ring screen raises it with every snooze, which is
 * the "increasingly challenging dismiss" behaviour. Pure + seedable so it is fully unit-testable.
 */
object Challenges {
    const val MIN_LEVEL = 1
    const val MAX_LEVEL = 5

    fun levelFor(snoozesUsed: Int): Int = (MIN_LEVEL + snoozesUsed).coerceIn(MIN_LEVEL, MAX_LEVEL)

    fun math(level: Int, random: Random = Random.Default): MathProblem {
        return when (level.coerceIn(MIN_LEVEL, MAX_LEVEL)) {
            1 -> { val a = random.nextInt(10, 60); val b = random.nextInt(10, 60); MathProblem("$a + $b", a + b) }
            2 -> { val a = random.nextInt(50, 150); val b = random.nextInt(11, 50); MathProblem("$a - $b", a - b) }
            3 -> { val a = random.nextInt(3, 13); val b = random.nextInt(3, 13); val c = random.nextInt(5, 40); MathProblem("$a × $b + $c", a * b + c) }
            4 -> { val a = random.nextInt(6, 16); val b = random.nextInt(6, 16); val c = random.nextInt(10, a * b - 5); MathProblem("$a × $b − $c", a * b - c) }
            else -> {
                val a = random.nextInt(11, 30); val b = random.nextInt(6, 15); val c = random.nextInt(2, 9); val d = random.nextInt(5, (a + b) * c - 5)
                MathProblem("($a + $b) × $c − $d", (a + b) * c - d)
            }
        }
    }

    fun checkMath(problem: MathProblem, input: String): Boolean = input.trim().toIntOrNull() == problem.answer

    private val WORDS = listOf(
        "sunrise", "coffee", "morning", "bright", "window", "breakfast", "shower", "stretch", "garden", "river",
        "mountain", "orange", "gentle", "wake", "energy", "journey", "planet", "silver", "forest", "simple",
        "ocean", "winter", "summer", "melody", "harbor", "thunder", "meadow", "lantern", "compass", "velvet",
    )

    /** Level n => (n + 2) * ... words: 3, 5, 7, 9, 11. */
    fun typingPhrase(level: Int, random: Random = Random.Default): String {
        val count = 1 + 2 * level.coerceIn(MIN_LEVEL, MAX_LEVEL)
        return List(count) { WORDS[random.nextInt(WORDS.size)] }.joinToString(" ")
    }

    private fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")

    fun checkTyping(expected: String, input: String): Boolean = norm(expected) == norm(input)

    fun checkQr(expected: String, scanned: String): Boolean = expected.isNotBlank() && expected.trim() == scanned.trim()
}
