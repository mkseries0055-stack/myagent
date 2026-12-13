package com.example.myagent

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.ResolveInfo
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

// অ্যাপের "চোখ ও হাত": স্ক্রিন পড়া, ট্যাপ, লেখা, স্ক্রল, ব্যাক, হোম, অ্যাপ খোলা
class HandsService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: HandsService? = null

        fun enabled(): Boolean = instance != null
    }

    private val lock = Any()
    private val snapshot = ArrayList<AccessibilityNodeInfo>()
    private val snapshotText = ArrayList<String>()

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

    private fun isBlocked(pkg: String, label: String, blocked: List<String>): Boolean {
        val low = (pkg + " " + label).lowercase()
        for (b in blocked) {
            if (b.isNotEmpty() && low.contains(b.lowercase())) return true
        }
        return false
    }

    private fun clearSnapshotLocked() {
        for (n in snapshot) {
            try { n.recycle() } catch (_: Throwable) {}
        }
        snapshot.clear()
        snapshotText.clear()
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

    // বর্তমান অ্যাপ প্রাইভেট তালিকায় থাকলে তার নাম, না থাকলে null
    fun currentBlocked(blocked: List<String>): String? {
        val root = rootInActiveWindow ?: return null
        try {
            val pkg = root.packageName?.toString() ?: return null
            val label = appLabel(pkg)
            return if (isBlocked(pkg, label, blocked)) label else null
        } finally {
            try { root.recycle() } catch (_: Throwable) {}
        }
    }

    fun describe(id: Int): String {
        val t = synchronized(lock) { snapshotText.getOrNull(id - 1) }
        return t ?: "#$id"
    }

    fun readScreen(blocked: List<String>): String {
        val root = rootInActiveWindow
            ?: return "⚠️ স্ক্রিন পড়া যায়নি (সক্রিয় উইন্ডো পাওয়া যায়নি)।"
        try {
            val pkg = root.packageName?.toString() ?: "?"
            val label = appLabel(pkg)
            if (isBlocked(pkg, label, blocked)) {
                synchronized(lock) { clearSnapshotLocked() }
                return "[প্রাইভেট অ্যাপ: $label — এই অ্যাপের স্ক্রিন পড়া নিষিদ্ধ করা আছে]"
            }

            val sb = StringBuilder()
            sb.append("অ্যাপ: ").append(label).append(" (").append(pkg).append(")\n")
            if (pkg == packageName) {
                sb.append("(এটা এই এজেন্ট অ্যাপের নিজের স্ক্রিন। অন্য অ্যাপে যেতে open_app বা home ব্যবহার করো।)\n")
            }

            val newSnap = ArrayList<AccessibilityNodeInfo>()
            val newText = ArrayList<String>()
            val seen = HashSet<String>()

            fun walk(n: AccessibilityNodeInfo, depth: Int) {
                if (newSnap.size >= 150 || sb.length > 7000 || depth > 45) return
                if (!n.isVisibleToUser) return
                val line = nodeLine(n)
                if (line != null || n.isScrollable) {
                    val body = line ?: "[স্ক্রল তালিকা]"
                    if (line == null || seen.add(line)) {
                        newSnap.add(AccessibilityNodeInfo.obtain(n))
                        newText.add(body)
                        sb.append("[#").append(newSnap.size).append("] ").append(body).append('\n')
                    }
                }
                for (i in 0 until n.childCount) {
                    val c = n.getChild(i) ?: continue
                    walk(c, depth + 1)
                    try { c.recycle() } catch (_: Throwable) {}
                }
            }

            walk(root, 0)
            if (newSnap.isEmpty()) {
                sb.append("(স্ক্রিনে পড়ার মতো কোনো লেখা পাওয়া যায়নি, ছবি বা গেম হতে পারে)\n")
            }
            synchronized(lock) {
                clearSnapshotLocked()
                snapshot.addAll(newSnap)
                snapshotText.addAll(newText)
            }
            if (sb.length > 7000) sb.setLength(7000)
            return sb.toString()
        } finally {
            try { root.recycle() } catch (_: Throwable) {}
        }
    }

    private fun nodeById(id: Int): AccessibilityNodeInfo? =
        synchronized(lock) { snapshot.getOrNull(id - 1) }

    fun clickId(id: Int): String {
        val n = nodeById(id) ?: return "❌ #$id নম্বর নেই (আগে স্ক্রিন পড়তে হবে)"
        try { n.refresh() } catch (_: Throwable) {}
        var t: AccessibilityNodeInfo? = n
        var depth = 0
        while (t != null && depth < 7) {
            if (t.isClickable && t.isEnabled) {
                return if (t.performAction(AccessibilityNodeInfo.ACTION_CLICK)) "✅ ট্যাপ হয়েছে"
                else "❌ ট্যাপ হয়নি"
            }
            t = t.parent
            depth++
        }
        return if (n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) "✅ ট্যাপ হয়েছে"
        else "❌ ক্লিক করার মতো কিছু পাওয়া যায়নি"
    }

    fun typeId(id: Int, text: String): String {
        val n = nodeById(id) ?: return "❌ #$id নম্বর নেই (আগে স্ক্রিন পড়তে হবে)"
        try { n.refresh() } catch (_: Throwable) {}
        if (n.isPassword) return "❌ পাসওয়ার্ড ঘরে লেখা যায় না"
        if (!n.isEditable) return "❌ এটা লেখার ঘর নয়"
        n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return if (n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) "✅ লেখা হয়েছে"
        else "❌ লেখা যায়নি"
    }

    private fun findScrollable(n: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > 30) return null
        if (n.isScrollable && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            val r = findScrollable(c, depth + 1)
            if (r != null) return r
        }
        return null
    }

    fun scroll(forward: Boolean): String {
        var target: AccessibilityNodeInfo? = null
        synchronized(lock) {
            for (n in snapshot) {
                if (n.isScrollable) {
                    target = n
                    break
                }
            }
        }
        if (target == null) {
            val root = rootInActiveWindow
            if (root != null) target = findScrollable(root, 0)
        }
        val t = target ?: return "❌ স্ক্রল করার মতো তালিকা পাওয়া যায়নি"
        try { t.refresh() } catch (_: Throwable) {}
        val ok = t.performAction(
            if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        )
        return if (ok) "✅ স্ক্রল হয়েছে" else "❌ আর স্ক্রল করা যায় না (শেষ প্রান্তে হতে পারে)"
    }

    fun back(): String =
        if (performGlobalAction(GLOBAL_ACTION_BACK)) "✅ ব্যাক হয়েছে" else "❌ ব্যাক হয়নি"

    fun home(): String =
        if (performGlobalAction(GLOBAL_ACTION_HOME)) "✅ হোম স্ক্রিনে গেছে" else "❌ হোমে যাওয়া যায়নি"

    fun openApp(name: String, blocked: List<String>): String {
        val pm = packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = pm.queryIntentActivities(i, 0)
        val q = name.trim().lowercase()
        if (q.isEmpty()) return "❌ অ্যাপের নাম দেওয়া হয়নি"
        var best: ResolveInfo? = null
        for (r in list) {
            val lab = r.loadLabel(pm).toString().lowercase()
            if (lab == q) {
                best = r
                break
            }
            if (best == null && lab.contains(q)) best = r
        }
        val b = best ?: return "❌ \"$name\" নামের অ্যাপ পাওয়া যায়নি"
        val pkg = b.activityInfo.packageName
        val label = b.loadLabel(pm).toString()
        if (isBlocked(pkg, label, blocked)) return "❌ $label প্রাইভেট অ্যাপ, খোলা নিষিদ্ধ"
        val launch = pm.getLaunchIntentForPackage(pkg) ?: return "❌ $label খোলা যায়নি"
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launch)
        return "✅ $label খোলা হয়েছে"
    }
}
