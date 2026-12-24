package dev.coollauncher.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Person(val name: String, val number: String)

object Search {
    /**
     * How well [label] fits what was typed, lower is better, null for not at all. Besides plain
     * matches it takes initials ("cod" for Call of Duty) and forgets spaces and dashes ("ztune").
     */
    fun rank(label: String, query: String): Int? {
        val q = query.trim().lowercase()
        val l = label.lowercase()
        if (q.isEmpty()) return 0
        val words = l.split(' ', '-', '_', '.', ':').filter { it.isNotEmpty() }
        val tight = q.filter { it.isLetterOrDigit() }
        return when {
            l.startsWith(q) -> 0
            words.any { it.startsWith(q) } -> 1
            tight.length >= 2 && words.joinToString("") { it.take(1) }.startsWith(tight) -> 2
            q in l -> 3
            tight.length >= 2 && tight in l.filter { it.isLetterOrDigit() } -> 4
            else -> null
        }
    }

    fun apps(all: List<AppInfo>, query: String): List<AppInfo> =
        all.mapNotNull { a -> rank(a.label, query)?.let { a to it } }.sortedBy { it.second }.map { it.first }

    /** The answer to a sum like "18% of 2400" or "(45+5)*3", or null if it isn't one. */
    fun answer(query: String): String? {
        val s = query.lowercase().replace(Regex("\\bof\\b"), "*").replace(Regex("(?<=[0-9)%])\\s*[x×]\\s*(?=[0-9(.])"), "*").replace('÷', '/').replace(",", "").filterNot { it.isWhitespace() }.removeSuffix("=")
        if (s.none { it.isDigit() } || s.drop(1).none { it in "+-*/^%" }) return null
        val v = runCatching { Sum(s).solve() }.getOrNull() ?: return null
        if (!v.isFinite()) return null
        return BigDecimal(v).setScale(8, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    }

    /** + - * / ^ brackets and percent, where "200+10%" adds ten percent of 200 as calculators do. */
    private class Sum(private val s: String) {
        private var i = 0
        private var percent = false

        fun solve(): Double = sum().also { check(i == s.length) }
        private fun eat(c: Char) = (i < s.length && s[i] == c).also { if (it) i++ }

        private fun sum(): Double {
            var v = product()
            while (true) {
                val sign = if (eat('+')) 1 else if (eat('-')) -1 else return v
                percent = false
                val r = product()
                v += sign * if (percent) v * r else r
                percent = false
            }
        }

        private fun product(): Double {
            var v = power()
            while (true) when {
                eat('*') -> { v *= power(); percent = false }
                eat('/') -> { v /= power(); percent = false }
                else -> return v
            }
        }

        private fun power(): Double {
            if (eat('-')) return -power()
            var v = atom()
            if (eat('^')) v = v.pow(power())
            if (eat('%')) { v /= 100; percent = true }
            return v
        }

        private fun atom(): Double {
            if (eat('(')) return sum().also { check(eat(')')); percent = false }
            val from = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            return s.substring(from, i).toDouble()
        }
    }

    fun canReadContacts(context: Context) = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Up to four people with a phone number. Contacts are only looked at while you type a name. */
    suspend fun people(context: Context, query: String): List<Person> {
        val q = query.trim()
        if (q.length < 2 || !canReadContacts(context)) return emptyList()
        return withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.query(
                    Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(q)),
                    arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, "${Phone.STARRED} DESC, ${Phone.IS_SUPER_PRIMARY} DESC, ${Phone.DISPLAY_NAME}",
                )?.use { cur ->
                    buildList {
                        while (cur.moveToNext() && size < 24) add(Person(cur.getString(0) ?: continue, cur.getString(1) ?: continue))
                    }
                }.orEmpty().distinctBy { p -> p.name to p.number.filter { it.isDigit() }.takeLast(9) }.take(4)
            }.getOrDefault(emptyList())
        }
    }
}
