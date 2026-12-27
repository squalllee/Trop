package com.trop.android.network

/**
 * Lightweight offline Romanizer for Japanese Kana (Hiragana / Katakana) and Korean Hangul.
 * Zero external dependencies — fully compatible with Android 5.1 (API 22).
 */
object Romanizer {

    private val hangulInitials = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s",
        "ss", "", "j", "jj", "ch", "k", "t", "p", "h"
    )
    private val hangulMedials = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae",
        "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"
    )
    private val hangulFinals = arrayOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l",
        "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t"
    )

    private val kanaMap = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'を' to "wo", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o",
        'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo", 'っ' to "",
        'ー' to "-"
    )

    fun romanizeIfNeeded(text: String): String? {
        if (!needsRomanization(text)) return null
        val sb = StringBuilder(text.length * 2)
        for (ch in text) {
            when {
                ch in '\uAC00'..'\uD7A3' -> {
                    val code = ch.code - 0xAC00
                    val l = code / (21 * 28)
                    val v = (code % (21 * 28)) / 28
                    val t = code % 28
                    sb.append(hangulInitials[l]).append(hangulMedials[v]).append(hangulFinals[t])
                }
                ch in '\u30A1'..'\u30F6' -> {
                    val hira = (ch.code - 0x60).toChar()
                    sb.append(kanaMap[hira] ?: ch)
                }
                kanaMap.containsKey(ch) -> sb.append(kanaMap[ch])
                else -> sb.append(ch)
            }
        }
        val result = sb.toString().trim()
        return if (result == text.trim() || result.isEmpty()) null else result
    }

    private fun needsRomanization(text: String): Boolean =
        text.any { it in '\uAC00'..'\uD7A3' || it in '\u3040'..'\u30FF' }
}
