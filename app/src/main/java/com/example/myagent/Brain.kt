package com.example.myagent

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class BrainReply(val text: String, val show: Boolean = true)

// সক্রিয় API-তে মেসেজ পাঠায়। কোনো নিয়ম বা কী এখানে বসানো নেই, সব ফাইল থেকে আসে।
object Brain {

    fun ask(ctx: Context, text: String, isTask: Boolean, onResult: (BrainReply) -> Unit) {
        val app = ctx.applicationContext
        Thread {
            val r = try {
                call(app)
            } catch (t: Throwable) {
                BrainReply("⚠️ " + (t.message ?: t.toString()))
            }
            onResult(r)
        }.start()
    }

    private fun call(app: Context): BrainReply {
        val entry = ApiStore.active(app)
            ?: return BrainReply("⚠️ এখনো কোনো API যোগ করা হয়নি।\n☰ → সেটিংস → AI সংযোগে গিয়ে যোগ করুন।")

        val secrets = AgentFiles.lines(app, AgentFiles.SECRETS)
        val map = LinkedHashMap<String, String>()
        val msgs = JSONArray()

        val rules = AgentFiles.read(app, AgentFiles.RULES)
        if (AgentFiles.hasContent(rules)) {
            msgs.put(
                JSONObject()
                    .put("role", "system")
                    .put("content", Redactor.mask(rules, secrets, map))
            )
        }

        val hist = ChatStore.messages().takeLast(20)
        for (m in hist) {
            if (m.text.startsWith("⚠️")) continue
            msgs.put(
                JSONObject()
                    .put("role", if (m.role == "u") "user" else "assistant")
                    .put("content", Redactor.mask(m.text, secrets, map))
            )
        }

        val body = JSONObject().put("model", entry.model).put("messages", msgs)

        var url = entry.url.trim()
        if (!url.contains("chat/completions")) {
            url = url.trimEnd('/') + "/chat/completions"
        }

        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20000
            conn.readTimeout = 90000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Authorization", "Bearer " + entry.key)
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                return BrainReply("⚠️ API ত্রুটি ($code)\n" + resp.take(400))
            }

            val root = JSONObject(resp)
            val choices = root.optJSONArray("choices")
            var text = ""
            if (choices != null && choices.length() > 0) {
                val msg = choices.getJSONObject(0).optJSONObject("message")
                if (msg != null && !msg.isNull("content")) text = msg.getString("content")
            }
            if (text.isBlank()) text = "⚠️ খালি উত্তর এসেছে"
            return BrainReply(Redactor.unmask(text, map))
        } finally {
            conn.disconnect()
        }
    }
}
