package com.example.myagent

import android.content.Context
import java.io.File

// নিয়ম, গোপন শব্দ, প্রাইভেট নোট: সব সাধারণ ফাইলে
object AgentFiles {
    const val RULES = "rules.txt"
    const val SECRETS = "secrets.txt"
    const val NOTES = "private_notes.txt"

    private const val DEFAULT_RULES =
        "# নিষিদ্ধ (এগুলো কখনো করবে না)\n\n# পার্সোনাল (এগুলো প্রাইভেট)\n\n# কীভাবে করবে (আমার পছন্দ)\n\n"

    private fun f(ctx: Context, name: String) = File(ctx.applicationContext.filesDir, name)

    fun read(ctx: Context, name: String): String {
        return try {
            val file = f(ctx, name)
            if (!file.exists()) {
                if (name == RULES) {
                    file.writeText(DEFAULT_RULES)
                    DEFAULT_RULES
                } else {
                    ""
                }
            } else {
                file.readText()
            }
        } catch (_: Throwable) {
            ""
        }
    }

    fun write(ctx: Context, name: String, text: String) {
        try {
            f(ctx, name).writeText(text)
        } catch (_: Throwable) {
        }
    }

    fun lines(ctx: Context, name: String): List<String> =
        read(ctx, name).lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    fun hasContent(text: String): Boolean =
        text.lines().any {
            val t = it.trim()
            t.isNotEmpty() && !t.startsWith("#")
        }
}

// AI-র কাছে পাঠানোর আগে গোপন তথ্য ঢেকে দেওয়া, উত্তর এলে ফোনেই আবার বসানো
object Redactor {
    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val longKey =
        Regex("\\b(?=[A-Za-z0-9_\\-]*\\d)(?=[A-Za-z0-9_\\-]*[A-Za-z])[A-Za-z0-9_\\-]{32,}\\b")
    private val bdPhone = Regex("(?<!\\d)(?:\\+?88)?01[3-9]\\d{8}(?!\\d)")
    private val intlPhone = Regex("(?<!\\d)\\+\\d{10,14}(?!\\d)")
    private val card = Regex("\\b(?:\\d[ -]?){13,19}\\b")

    private fun placeholder(value: String, map: LinkedHashMap<String, String>): String {
        for ((k, v) in map) {
            if (v == value) return k
        }
        val k = "[[S" + (map.size + 1) + "]]"
        map[k] = value
        return k
    }

    fun mask(text: String, secrets: List<String>, map: LinkedHashMap<String, String>): String {
        var t = text
        for (s in secrets.sortedByDescending { it.length }) {
            if (s.length < 2) continue
            if (t.contains(s, ignoreCase = true)) {
                t = t.replace(s, placeholder(s, map), ignoreCase = true)
            }
        }
        t = email.replace(t) { placeholder(it.value, map) }
        t = longKey.replace(t) { placeholder(it.value, map) }
        t = bdPhone.replace(t) { placeholder(it.value, map) }
        t = intlPhone.replace(t) { placeholder(it.value, map) }
        t = card.replace(t) { placeholder(it.value, map) }
        return t
    }

    fun unmask(text: String, map: LinkedHashMap<String, String>): String {
        var t = text
        for ((k, v) in map) t = t.replace(k, v)
        return t
    }
}
