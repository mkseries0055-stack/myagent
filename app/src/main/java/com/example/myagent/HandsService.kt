package com.example.myagent

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

// অ্যাপের "চোখ": বর্তমান স্ক্রিনের লেখা পড়ে (শুধু পড়া, কিছু ছোঁয় না)
class HandsService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: HandsService? = null

        fun enabled(): Boolean = instance != null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Throwable) {
        pkg
    }

    private fun nodeLine(n: AccessibilityNodeInfo): String? {
        if (n.isPassword) return "[পাসওয়ার্ড ঘর]"
        val raw = (n.text ?: n.contentDescription)?.toString()?.trim()
        if (raw.isNullOrEmpty()) return null
        val tag = when {
            n.isEditable -> "[লেখার ঘর] "
            n.isClickable -> "[বোতাম] "
            else -> ""
        }
        val t = if (raw.length > 240) raw.take(240) + "…" else raw
        return tag + t
    }

    fun readScreen(blocked: List<String>): String {
        val root = rootInActiveWindow
            ?: return "⚠️ স্ক্রিন পড়া যায়নি (সক্রিয় উইন্ডো পাওয়া যায়নি)।"
        try {
            val pkg = root.packageName?.toString() ?: "?"
            val label = appLabel(pkg)
            val low = (pkg + " " + label).lowercase()
            for (b in blocked) {
                if (b.isNotEmpty() && low.contains(b.lowercase())) {
                    return "[প্রাইভেট অ্যাপ: $label — এই অ্যাপের স্ক্রিন পড়া নিষিদ্ধ করা আছে]"
                }
            }

            val sb = StringBuilder()
            sb.append("অ্যাপ: ").append(label).append(" (").append(pkg).append(")\n")
            if (pkg == packageName) {
                sb.append("(এটা এই এজেন্ট অ্যাপের নিজের স্ক্রিন। অন্য অ্যাপের স্ক্রিন দেখতে রোবট চালু করে সেই অ্যাপ থেকে বলতে হয়।)\n")
            }

            val seen = HashSet<String>()
            var count = 0

            fun walk(n: AccessibilityNodeInfo, depth: Int) {
                if (count >= 150 || sb.length > 7000 || depth > 45) return
                if (!n.isVisibleToUser) return
                val line = nodeLine(n)
                if (line != null && seen.add(line)) {
                    sb.append("• ").append(line).append('\n')
                    count++
                }
                for (i in 0 until n.childCount) {
                    val c = n.getChild(i) ?: continue
                    walk(c, depth + 1)
                    try { c.recycle() } catch (_: Throwable) {}
                }
            }

            walk(root, 0)
            if (count == 0) {
                sb.append("(স্ক্রিনে পড়ার মতো কোনো লেখা পাওয়া যায়নি, ছবি বা গেম হতে পারে)\n")
            }
            if (sb.length > 7000) sb.setLength(7000)
            return sb.toString()
        } finally {
            try { root.recycle() } catch (_: Throwable) {}
        }
    }
}
