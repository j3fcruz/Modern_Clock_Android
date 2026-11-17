package com.patronhubdevs.modernclock.core

import com.patronhubdevs.modernclock.core.challenge.ChallengeType
import com.patronhubdevs.modernclock.core.challenge.Challenges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ChallengesTest {
    @Test fun level_escalatesWithSnoozes_andClamps() {
        assertEquals(1, Challenges.levelFor(0))
        assertEquals(3, Challenges.levelFor(2))
        assertEquals(Challenges.MAX_LEVEL, Challenges.levelFor(50))
    }

    @Test fun math_answersAreConsistentAtEveryLevel() {
        val rnd = Random(1234)
        for (level in 1..5) repeat(200) {
            val p = Challenges.math(level, rnd)
            assertTrue(Challenges.checkMath(p, p.answer.toString()))
            assertTrue(Challenges.checkMath(p, "  ${p.answer} "))
            assertFalse(Challenges.checkMath(p, (p.answer + 1).toString()))
            assertFalse(Challenges.checkMath(p, "abc"))
            assertTrue("answer should stay positive: ${p.text} = ${p.answer}", p.answer > 0)
        }
    }

    @Test fun math_expressionActuallyEvaluatesToAnswer() {
        // Independent evaluation of the printed expression guards against text/answer drift.
        fun eval(t: String): Int {
            val s = t.replace('×', '*').replace('−', '-')
            // tiny recursive-descent evaluator: + - * and parentheses
            var i = 0
            fun peek() = if (i < s.length) s[i] else '\u0000'
            fun skip() { while (peek() == ' ') i++ }
            lateinit var expr: () -> Int
            fun atom(): Int { skip(); if (peek() == '(') { i++; val v = expr(); skip(); i++; return v }
                val st = i; while (peek().isDigit()) i++; return s.substring(st, i).toInt() }
            fun term(): Int { var v = atom(); skip(); while (peek() == '*') { i++; v *= atom(); skip() }; return v }
            expr = { var v = term(); skip(); while (peek() == '+' || peek() == '-') { val op = s[i++]; val r = term(); v = if (op == '+') v + r else v - r; skip() }; v }
            return expr()
        }
        val rnd = Random(99)
        for (level in 1..5) repeat(100) { val p = Challenges.math(level, rnd); assertEquals(p.text, p.answer, eval(p.text)) }
    }

    @Test fun typing_phraseLengthGrows_andMatchingIsForgiving() {
        val rnd = Random(5)
        assertEquals(3, Challenges.typingPhrase(1, rnd).split(" ").size)
        assertEquals(11, Challenges.typingPhrase(5, rnd).split(" ").size)
        val p = Challenges.typingPhrase(2, rnd)
        assertTrue(Challenges.checkTyping(p, p.uppercase()))
        assertTrue(Challenges.checkTyping(p, "  " + p.replace(" ", "   ") + " "))
        assertFalse(Challenges.checkTyping(p, p + " extra"))
        assertFalse(Challenges.checkTyping(p, ""))
    }

    @Test fun qr_requiresExactNonBlankMatch() {
        assertTrue(Challenges.checkQr("BATHROOM-42", " BATHROOM-42\n"))
        assertFalse(Challenges.checkQr("BATHROOM-42", "bathroom-42"))
        assertFalse(Challenges.checkQr("", ""))
        assertFalse(Challenges.checkQr("   ", "   "))
    }

    @Test fun parse() {
        assertEquals(ChallengeType.QR, ChallengeType.parse("QR"))
        assertEquals(ChallengeType.NONE, ChallengeType.parse("bogus"))
    }
}
