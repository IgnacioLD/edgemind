// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.tool

import kotlin.math.sqrt

// Works out the sum in a transcribed request ("cuánto es 15 por 12", "what's 20% of 80",
// "Wurzel aus 144") in any of the six languages; the router only says it is a sum. Numbers must be
// digits, which is how the recognizer writes them. Null when there is no complete sum to work out.
internal fun solveSum(text: String): Double? {
    var s = " " + text.normalized() + " "
    for ((pattern, op) in PHRASES) s = s.replace(pattern, " $op ").replace(SPACES, " ")
    // A verb decides what the joining word means: "divide 10 por 2", "multiplica 3 por 4", "suma 2 y 3".
    val join = when {
        DIVIDE_VERB.containsMatchIn(s) -> "/"
        MULTIPLY_VERB.containsMatchIn(s) -> "*"
        ADD_VERB.containsMatchIn(s) -> "+"
        else -> null
    }
    if (join != null) s = s.replace(JOINERS, " $join ")
    s = s.replace(TIMES_WORDS, " * ")
    val tokens = TOKEN.findAll(s).map { it.value }.toList()
    if (tokens.none { it in OPS }) return null
    return Parser(tokens).run { expression().takeIf { done() } }?.takeIf { it.isFinite() }
}

private val OPS = setOf("+", "-", "*", "/", "%of", "sqrt")

private fun words(vararg w: String) = Regex("(?<= )(${w.joinToString("|")})(?= )")

// Folded (no accents, lower case, punctuation as spaces), longest phrases first.
private val PHRASES = listOf(
    words("por favor", "per favore") to "",
    words("raiz cuadrada de", "raiz quadrada de", "racine carree de", "radice quadrata di", "square root of", "wurzel aus", "quadratwurzel aus", "quadratwurzel von") to "sqrt",
    Regex("(?<=\\d) (por ciento|por cento|pour cent|per cento|percent|prozent)(?= )") to "%",
    Regex("(?<=\\d) ?% (de|of|von|di|du|des|da)(?= )") to "%of",
    words("dividido por", "dividido entre", "a dividir por", "divided by", "divise par", "geteilt durch", "diviso per", "diviso", "entre") to "/",
    words("multiplicado por", "multiplied by", "multiplie par", "moltiplicato per", "moltiplicato", "mal") to "*",
    words("mas", "plus", "mais", "piu") to "+",
    words("menos", "minus", "moins", "meno") to "-",
)
private val TIMES_WORDS = words("por", "vezes", "fois", "times", "per", "x")
private val DIVIDE_VERB = words("divide", "dividi", "divise", "teile", "dividir")
private val MULTIPLY_VERB = words("multiplica", "multiply", "multiplie", "multipliziere", "moltiplica")
private val ADD_VERB = words("suma", "soma", "add", "additionne", "addiere", "somma")
private val JOINERS = words("por", "entre", "by", "par", "durch", "mit", "per", "y", "e", "and", "et", "und")
private val SPACES = Regex(" +")
private val TOKEN = Regex("\\d+(?:[.,]\\d+)*|%of|sqrt|[-+*/]")

private fun String.normalized(): String =
    java.text.Normalizer.normalize(lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "")
        .replace("×", " * ").replace("÷", " / ").replace("√", " sqrt ")
        .replace(Regex("[^\\p{L}\\p{N}.,%+*/-]+|(?<!\\d)[.,]|[.,](?!\\d)"), " ")
        .replace(Regex("(?<=\\d)(?=[%+*/-])|(?<=[%+*/-])(?=\\d)"), " ")

// "1.500" and "1,500" are thousands; "3,5" and "3.5" are decimals.
private fun number(token: String): Double? = when {
    Regex("\\d{1,3}([.,]\\d{3})+").matches(token) -> token.replace(Regex("[.,]"), "").toDoubleOrNull()
    else -> token.replace(',', '.').toDoubleOrNull()
}

// expression := term (("+" | "-") term)*; term := factor (("*" | "/" | "%of") factor)*;
// factor := "sqrt" factor | number
private class Parser(private val tokens: List<String>) {
    private var i = 0

    fun done() = i == tokens.size

    fun expression(): Double? {
        var v = term() ?: return null
        while (i < tokens.size && tokens[i] in setOf("+", "-")) {
            val op = tokens[i++]
            val r = term() ?: return null
            v = if (op == "+") v + r else v - r
        }
        return v
    }

    private fun term(): Double? {
        var v = factor() ?: return null
        while (i < tokens.size && tokens[i] in setOf("*", "/", "%of")) {
            val op = tokens[i++]
            val r = factor() ?: return null
            v = when (op) {
                "*" -> v * r
                "/" -> if (r == 0.0) return null else v / r
                else -> v / 100 * r
            }
        }
        return v
    }

    private fun factor(): Double? {
        if (i >= tokens.size) return null
        val t = tokens[i++]
        return if (t == "sqrt") factor()?.takeIf { it >= 0 }?.let { sqrt(it) } else number(t)
    }
}
