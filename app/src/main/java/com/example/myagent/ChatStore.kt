package com.example.myagent

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

data class Msg(val role: String, val text: String, val ts: Long) // role: "u" = আপনি, "a" = এজেন্ট

class Conv(val id: Long, var title: String, val project: Boolean) {
    val msgs = ArrayList<Msg>()
    var updated = id
}

// একটি সাধারণ চ্যাট + আলাদা আলাদা প্রজেক্ট। অ্যাপ ও রোবটের বাবল একই ইতিহাস শেয়ার করে।
object ChatStore {
    const val GENERAL_ID = 1L

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val general = Conv(GENERAL_ID, "সাধারণ চ্যাট", false)
    private val projects = ArrayList<Conv>()
    private var currentId = GENERAL_ID
    private var loaded = false
    @Volatile private var w = false

    val waiting: Boolean get() = w

    private fun file(ctx: Context) = File(ctx.filesDir, "chats.json")

    @Synchronized
    fun ensureLoaded(ctx: Context) {
        if (loaded) return
        loaded = true
        try {
            val f = file(ctx)
            if (f.exists()) {
                val root = JSONObject(f.readText())
                val cur = root.optLong("current", GENERAL_ID)
                val arr = root.optJSONArray("convs") ?: JSONArray()
                val merged = ArrayList<Msg>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val isProj = o.optBoolean("project", false)
                    val c = Conv(o.getLong("id"), o.optString("title", "প্রজেক্ট"), isProj)
                    c.updated = o.optLong("updated", c.id)
                    val ms = o.optJSONArray("msgs") ?: JSONArray()
                    for (j in 0 until ms.length()) {
                        val m = ms.getJSONObject(j)
                        val msg = Msg(m.optString("r", "u"), m.optString("t", ""), m.optLong("ts", 0L))
                        if (isProj) c.msgs.add(msg) else merged.add(msg)
                    }
                    if (isProj) projects.add(c)
                }
                // আগের সব সাধারণ চ্যাট একটিতে মিশে যায়
                merged.sortBy { it.ts }
                general.msgs.addAll(merged)
                currentId = if (cur == GENERAL_ID || projects.any { it.id == cur }) cur else GENERAL_ID
            }
        } catch (_: Throwable) {
        }
    }

    private fun currentLocked(): Conv {
        if (currentId == GENERAL_ID) return general
        val p = projects.firstOrNull { it.id == currentId }
        if (p != null) return p
        currentId = GENERAL_ID
        return general
    }

    @Synchronized
    fun messages(): List<Msg> = ArrayList(currentLocked().msgs)

    @Synchronized
    fun currentTitle(): String = currentLocked().title

    @Synchronized
    fun currentId(): Long = currentLocked().id

    @Synchronized
    fun currentIsProject(): Boolean = currentLocked().project

    @Synchronized
    fun lastAi(): String = currentLocked().msgs.lastOrNull { it.role == "a" }?.text ?: ""

    @Synchronized
    fun projectList(): List<Pair<Long, String>> =
        projects.sortedByDescending { it.updated }.map { Pair(it.id, it.title) }

    fun add(ctx: Context, role: String, text: String) {
        synchronized(this) {
            ensureLoaded(ctx)
            val c = currentLocked()
            c.msgs.add(Msg(role, text, System.currentTimeMillis()))
            c.updated = System.currentTimeMillis()
            save(ctx)
        }
        changed()
    }

    fun openGeneral(ctx: Context) {
        synchronized(this) {
            ensureLoaded(ctx)
            currentId = GENERAL_ID
            save(ctx)
        }
        changed()
    }

    fun openProject(ctx: Context, id: Long) {
        synchronized(this) {
            ensureLoaded(ctx)
            if (projects.any { it.id == id }) currentId = id
            save(ctx)
        }
        changed()
    }

    fun newProject(ctx: Context, name: String): Long {
        var id = 0L
        synchronized(this) {
            ensureLoaded(ctx)
            val title = name.trim().ifEmpty { "নতুন প্রজেক্ট" }
            val c = Conv(System.currentTimeMillis(), title, true)
            projects.add(c)
            currentId = c.id
            id = c.id
            save(ctx)
        }
        changed()
        return id
    }

    fun renameProject(ctx: Context, id: Long, name: String) {
        synchronized(this) {
            ensureLoaded(ctx)
            val p = projects.firstOrNull { it.id == id }
            if (p != null && name.trim().isNotEmpty()) p.title = name.trim()
            save(ctx)
        }
        changed()
    }

    fun deleteProject(ctx: Context, id: Long) {
        synchronized(this) {
            ensureLoaded(ctx)
            projects.removeAll { it.id == id }
            if (currentId == id) currentId = GENERAL_ID
            save(ctx)
        }
        changed()
    }

    fun clearGeneral(ctx: Context) {
        synchronized(this) {
            ensureLoaded(ctx)
            general.msgs.clear()
            save(ctx)
        }
        changed()
    }

    fun setWaiting(b: Boolean) {
        w = b
        changed()
    }

    private fun convJson(c: Conv): JSONObject {
        val o = JSONObject()
        o.put("id", c.id)
        o.put("title", c.title)
        o.put("updated", c.updated)
        o.put("project", c.project)
        val ms = JSONArray()
        for (m in c.msgs) {
            val mo = JSONObject()
            mo.put("r", m.role)
            mo.put("t", m.text)
            mo.put("ts", m.ts)
            ms.put(mo)
        }
        o.put("msgs", ms)
        return o
    }

    private fun save(ctx: Context) {
        try {
            val root = JSONObject()
            root.put("current", currentId)
            val arr = JSONArray()
            arr.put(convJson(general))
            for (p in projects) arr.put(convJson(p))
            root.put("convs", arr)
            file(ctx).writeText(root.toString())
        } catch (_: Throwable) {
        }
    }

    fun addListener(l: () -> Unit) {
        listeners.add(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }

    private fun changed() {
        main.post {
            for (l in listeners) {
                try { l() } catch (_: Throwable) {}
            }
        }
    }
}
