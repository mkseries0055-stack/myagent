package com.example.myagent

import android.content.Context

data class BrainReply(val text: String, val show: Boolean = true)

// আপাতত নকল উত্তর। আসল AI সংযোগ পরের ধাপে এখানেই বসবে।
object Brain {

    // অস্থায়ী: আসল AI যুক্ত হলে AI নিজেই ঠিক করবে এটা কাজ না প্রশ্ন, তখন এই তালিকা বাদ যাবে
    private val taskEnds = listOf(
        "করো", "কর", "করুন", "দাও", "দিন", "পাঠাও", "পাঠান",
        "খোলো", "খুলো", "খুলুন", "চালাও", "চালান", "বাজাও", "বাজান"
    )
    private val taskStarts = listOf(
        "open ", "send ", "call ", "play ", "turn ", "set ", "search ", "message ", "text "
    )
    private val questionEnds = listOf(
        "কী", "কি", "কেন", "কীভাবে", "কিভাবে", "কত", "কোনটা", "কোথায়", "কখন", "নাকি", "কে"
    )

    fun isTask(text: String): Boolean {
        val raw = text.trim()
        if (raw.isEmpty() || raw.contains("?")) return false
        val s = raw.trimEnd('।', '.', '!', ' ').lowercase()
        if (taskStarts.any { s.startsWith(it) }) return true
        if (questionEnds.any { s.endsWith(it) }) return false
        return taskEnds.any { s.endsWith(it) }
    }

    fun ask(ctx: Context, text: String, isTask: Boolean, onResult: (BrainReply) -> Unit) {
        Thread {
            try {
                Thread.sleep(1400)
            } catch (_: Throwable) {
            }
            val msg = if (isTask) {
                "কাজের ক্ষমতা (চোখ-হাত) এখনো যোগ হয়নি, সেটা পরের ধাপে আসছে।\n\nআপনার আদেশ: $text"
            } else {
                "আমি এখনো কোনো AI-র সাথে যুক্ত নই (API সেটিংস পরের ধাপে আসছে)।\n\nআপনি লিখেছেন: $text"
            }
            onResult(BrainReply(msg))
        }.start()
    }
}
