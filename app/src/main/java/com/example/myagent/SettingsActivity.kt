package com.example.myagent

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class SettingsActivity : AppCompatActivity() {

    private val bg = Color.parseColor("#0B1220")
    private val card = Color.parseColor("#111827")
    private val cyan = Color.parseColor("#22D3EE")
    private val gray = Color.parseColor("#9CA3AF")
    private val lineCol = Color.parseColor("#1F2937")
    private val BACK = "M19,12H5M11,6l-6,6l6,6"

    private lateinit var content: LinearLayout
    private var password: CharArray? = null
    private val entries = ArrayList<ApiEntry>()

    private val treeLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) onFolderPicked(uri)
        }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun toast(t: String) {
        Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    }

    private fun rounded(c: Int, r: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(c)
        cornerRadius = dp(r).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun lpTop(m: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(m) }

    private fun heading(t: String): TextView = TextView(this).apply {
        text = t
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(cyan)
        setPadding(dp(22), dp(18), dp(16), dp(4))
    }

    private fun body(t: String): TextView = TextView(this).apply {
        text = t
        textSize = 13f
        setTextColor(gray)
        setLineSpacing(0f, 1.15f)
    }

    private fun addCard(): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(card, 16)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        content.addView(
            c,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(16), dp(6), dp(16), dp(6)) }
        )
        return c
    }

    private fun btn(text: String, filled: Boolean, onClick: () -> Unit): TextView = TextView(this).apply {
        this.text = text
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(if (filled) Color.parseColor("#0B1220") else cyan)
        background = if (filled) rounded(cyan, 14) else GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), cyan)
        }
        setPadding(dp(14), dp(12), dp(14), dp(12))
        setOnClickListener { onClick() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(16), dp(6))
        }
        val back = FrameLayout(this).apply {
            addView(
                lineIcon(this@SettingsActivity, BACK, Color.WHITE, 22),
                FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
            )
            setOnClickListener { finish() }
        }
        top.addView(back, LinearLayout.LayoutParams(dp(46), dp(46)))
        top.addView(TextView(this).apply {
            text = "সেটিংস"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        root.addView(top)

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(32))
        }
        root.addView(
            ScrollView(this).apply { addView(content) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        setContentView(root)
        render()
    }

    override fun onStart() {
        super.onStart()
        render()
    }

    override fun onStop() {
        // বেরিয়ে গেলে নিজে লক হয়ে যায়
        if (!isChangingConfigurations) {
            password?.fill('\u0000')
            password = null
            entries.clear()
        }
        super.onStop()
    }

    private fun render() {
        content.removeAllViews()
        buildApi()
        buildFiles()
        buildBackup()
    }

    // ---------- API অংশ ----------

    private fun buildApi() {
        content.addView(heading("AI সংযোগ (API)"))
        val c = addCard()

        if (!Secure.hasVault(this)) {
            c.addView(body("API কী নিরাপদে রাখতে আগে একটি পাসওয়ার্ড দিন। পাসওয়ার্ড ছাড়া কেউ কী যোগ বা সরাতে পারবে না। পাসওয়ার্ড ভুলে গেলে ফেরত আনার উপায় নেই।"))
            c.addView(btn("পাসওয়ার্ড দিন", true) { setPasswordDialog() }, lpTop(12))
            return
        }

        val pw = password
        if (pw == null) {
            val saved = ApiStore.list(this)
            c.addView(body(
                if (saved.isEmpty()) "লক করা আছে। কোনো API সক্রিয় নেই।"
                else "লক করা আছে। ${saved.size} টি API সংরক্ষিত।"
            ))
            for (e in saved) {
                c.addView(body("•  ${e.name}  —  ${e.model}"), lpTop(6))
            }
            c.addView(btn("পাসওয়ার্ড দিয়ে খুলুন", true) { unlockDialog() }, lpTop(12))
            return
        }

        // খোলা অবস্থা
        val active = ApiStore.activeId(this)
        if (entries.isEmpty()) {
            c.addView(body("কোনো API যোগ করা নেই।"))
        }
        for (e in entries) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(10), 0, dp(10))
                setOnClickListener { entryOptions(e) }
            }
            val isActive = e.id == active || (active == 0L && e.id == entries.first().id)
            row.addView(TextView(this).apply {
                text = e.name + if (isActive) "   ✓ সক্রিয়" else ""
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (isActive) cyan else Color.WHITE)
            })
            row.addView(body(e.model))
            c.addView(row)
            val l = View(this)
            l.setBackgroundColor(lineCol)
            c.addView(l, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
        }
        c.addView(btn("+ নতুন API যোগ করুন", true) { entryDialog(null) }, lpTop(14))
        c.addView(btn("পাসওয়ার্ড বদলান", false) { changePasswordDialog() }, lpTop(8))
        c.addView(btn("লক করুন", false) {
            password?.fill('\u0000')
            password = null
            entries.clear()
            render()
        }, lpTop(8))
    }

    private fun persistAsync(onDone: (Boolean) -> Unit) {
        val pw = password
        if (pw == null) {
            onDone(false)
            return
        }
        val snapshot = ArrayList(entries)
        Thread {
            val ok = try {
                Secure.saveVault(this, pw, snapshot)
                Secure.saveRuntime(this, snapshot)
            } catch (_: Throwable) {
                false
            }
            runOnUiThread { onDone(ok) }
        }.start()
    }

    private fun passField(hint: String): EditText = EditText(this).apply {
        this.hint = hint
        setSingleLine(true)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    }

    private fun holder(vararg views: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(8), dp(20), 0)
        for (v in views) addView(v)
    }

    private fun setPasswordDialog() {
        val a = passField("নতুন পাসওয়ার্ড (কমপক্ষে ৪ অক্ষর)")
        val b = passField("আবার লিখুন")
        AlertDialog.Builder(this)
            .setTitle("পাসওয়ার্ড দিন")
            .setView(holder(a, b))
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("ঠিক আছে") { _, _ ->
                val p1 = a.text.toString()
                val p2 = b.text.toString()
                if (p1.length < 4) {
                    toast("কমপক্ষে ৪ অক্ষর দিন")
                } else if (p1 != p2) {
                    toast("দুটি পাসওয়ার্ড মেলেনি")
                } else {
                    val pw = p1.toCharArray()
                    Thread {
                        val ok = try {
                            Secure.saveVault(this, pw, emptyList())
                            Secure.saveRuntime(this, emptyList())
                        } catch (_: Throwable) {
                            false
                        }
                        runOnUiThread {
                            if (ok) {
                                password = pw
                                entries.clear()
                                toast("পাসওয়ার্ড বসেছে ✅")
                            } else {
                                toast("নিরাপদ স্টোর চালু করা যায়নি")
                            }
                            render()
                        }
                    }.start()
                }
            }
            .show()
    }

    private fun unlockDialog() {
        val a = passField("পাসওয়ার্ড")
        AlertDialog.Builder(this)
            .setTitle("API খুলুন")
            .setView(holder(a))
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("খুলুন") { _, _ ->
                val pw = a.text.toString().toCharArray()
                toast("যাচাই হচ্ছে…")
                Thread {
                    val r = Secure.openVault(this, pw)
                    runOnUiThread {
                        if (r == null) {
                            toast("ভুল পাসওয়ার্ড")
                        } else {
                            password = pw
                            entries.clear()
                            entries.addAll(r)
                            Secure.saveRuntime(this, entries)
                            val cur = ApiStore.activeId(this)
                            if (entries.isNotEmpty() && entries.none { it.id == cur }) {
                                ApiStore.setActive(this, entries.first().id)
                            }
                            render()
                        }
                    }
                }.start()
            }
            .show()
    }

    private fun changePasswordDialog() {
        val a = passField("নতুন পাসওয়ার্ড (কমপক্ষে ৪ অক্ষর)")
        val b = passField("আবার লিখুন")
        AlertDialog.Builder(this)
            .setTitle("পাসওয়ার্ড বদলান")
            .setView(holder(a, b))
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("ঠিক আছে") { _, _ ->
                val p1 = a.text.toString()
                val p2 = b.text.toString()
                if (p1.length < 4) {
                    toast("কমপক্ষে ৪ অক্ষর দিন")
                } else if (p1 != p2) {
                    toast("দুটি পাসওয়ার্ড মেলেনি")
                } else {
                    password = p1.toCharArray()
                    persistAsync { ok ->
                        toast(if (ok) "পাসওয়ার্ড বদলেছে ✅" else "সেভ করা যায়নি")
                        render()
                    }
                }
            }
            .show()
    }

    private fun entryOptions(e: ApiEntry) {
        AlertDialog.Builder(this)
            .setTitle(e.name)
            .setItems(arrayOf("সক্রিয় করুন", "সম্পাদনা করুন", "মুছুন")) { _, which ->
                when (which) {
                    0 -> {
                        ApiStore.setActive(this, e.id)
                        render()
                    }
                    1 -> entryDialog(e)
                    else -> AlertDialog.Builder(this)
                        .setMessage("\"${e.name}\" মুছবেন?")
                        .setNegativeButton("না", null)
                        .setPositiveButton("মুছুন") { _, _ ->
                            entries.removeAll { it.id == e.id }
                            if (ApiStore.activeId(this) == e.id) {
                                ApiStore.setActive(this, entries.firstOrNull()?.id ?: 0L)
                            }
                            persistAsync { ok ->
                                if (!ok) toast("সেভ করা যায়নি")
                                render()
                            }
                        }
                        .show()
                }
            }
            .show()
    }

    private fun entryDialog(old: ApiEntry?) {
        fun field(hint: String, value: String, secret: Boolean): EditText = EditText(this).apply {
            this.hint = hint
            setText(value)
            setSingleLine(true)
            inputType = if (secret) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            }
        }

        val etName = field("নাম (যেমন Groq)", old?.name ?: "", false)
        val etUrl = field("এন্ডপয়েন্ট URL (https://…)", old?.url ?: "", false)
        val etModel = field("মডেলের নাম", old?.model ?: "", false)
        val etKey = field(
            if (old != null) "API কী (খালি রাখলে আগেরটাই থাকবে)" else "API কী",
            "", true
        )

        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun chip(label: String, url: String) {
            chips.addView(TextView(this).apply {
                text = label
                textSize = 12f
                setTextColor(cyan)
                background = GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), cyan)
                }
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener {
                    etName.setText(label)
                    etUrl.setText(url)
                }
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = dp(8) })
        }
        chip("Groq", "https://api.groq.com/openai/v1/chat/completions")
        chip("OpenRouter", "https://openrouter.ai/api/v1/chat/completions")

        val scroll = ScrollView(this).apply {
            addView(holder(chips, etName, etUrl, etModel, etKey))
        }

        val dlg = AlertDialog.Builder(this)
            .setTitle(if (old == null) "নতুন API" else "API সম্পাদনা")
            .setView(scroll)
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("সেভ", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = etName.text.toString().trim()
                val url = etUrl.text.toString().trim()
                val model = etModel.text.toString().trim()
                val keyIn = etKey.text.toString().trim()
                if (name.isEmpty() || url.isEmpty() || model.isEmpty() || (old == null && keyIn.isEmpty())) {
                    toast("সব ঘর পূরণ করুন")
                } else if (!url.startsWith("https://")) {
                    toast("URL https:// দিয়ে শুরু হতে হবে")
                } else {
                    val key = if (keyIn.isEmpty()) (old?.key ?: "") else keyIn
                    val e = ApiEntry(old?.id ?: System.currentTimeMillis(), name, url, model, key)
                    val idx = entries.indexOfFirst { it.id == e.id }
                    if (idx >= 0) entries[idx] = e else entries.add(e)
                    if (entries.size == 1 || ApiStore.activeId(this) == 0L) {
                        ApiStore.setActive(this, e.id)
                    }
                    dlg.dismiss()
                    persistAsync { ok ->
                        toast(if (ok) "সেভ হয়েছে ✅" else "সেভ করা যায়নি")
                        render()
                    }
                }
            }
        }
        dlg.show()
    }

    // ---------- নিয়ম, গোপন শব্দ, প্রাইভেট নোট ----------

    private fun buildFiles() {
        content.addView(heading("নিয়ম ও গোপনীয়তা"))
        val c = addCard()
        c.addView(body("নিয়ম: AI-কে নির্দেশ হিসেবে যায়। এখানে কোনো গোপন তথ্য লিখবেন না।"))
        c.addView(btn("নিয়ম সম্পাদনা", false) {
            editFile("নিয়ম", AgentFiles.RULES, "বাংলায় লিখুন কী নিষিদ্ধ, কী পার্সোনাল, কীভাবে করবে")
        }, lpTop(8))
        c.addView(body("গোপন শব্দ: নাম, নম্বর ইত্যাদি, প্রতি লাইনে একটি। পাঠানোর আগে ঢেকে যাবে, উত্তরে ফোনেই ফিরবে।"), lpTop(16))
        c.addView(btn("গোপন শব্দ সম্পাদনা", false) {
            editFile("গোপন শব্দ", AgentFiles.SECRETS, "প্রতি লাইনে একটি শব্দ বা নম্বর")
        }, lpTop(8))
        c.addView(body("প্রাইভেট নোট: শুধু ফোনে থাকে, কখনো AI-র কাছে যায় না।"), lpTop(16))
        c.addView(btn("প্রাইভেট নোট সম্পাদনা", false) {
            editFile("প্রাইভেট নোট", AgentFiles.NOTES, "আপনার ব্যক্তিগত নোট")
        }, lpTop(8))
    }

    private fun editFile(title: String, name: String, hint: String) {
        val et = EditText(this).apply {
            this.hint = hint
            setText(AgentFiles.read(this@SettingsActivity, name))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 8
            gravity = Gravity.TOP or Gravity.START
        }
        val box = ScrollView(this).apply { addView(holder(et)) }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(box)
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("সেভ") { _, _ ->
                AgentFiles.write(this, name, et.text.toString())
                toast("সেভ হয়েছে ✅")
            }
            .show()
    }

    // ---------- ব্যাকআপ ----------

    private fun buildBackup() {
        content.addView(heading("ব্যাকআপ"))
        val c = addCard()
        val t = Backup.treeUri(this)
        c.addView(body(
            if (t == null) "কোনো ফোল্ডার বাছা নেই। ফোল্ডার বাছলে চ্যাট, এনক্রিপ্টেড API ফাইল, নিয়ম ও নোট সেখানে কপি হবে। অ্যাপ বন্ধ হলে নিজে আপডেট হয়।"
            else "ফোল্ডার: ${Backup.folderLabel(t)}\nঅ্যাপ বন্ধ হলে নিজে ব্যাকআপ হয়।"
        ))
        c.addView(btn(if (t == null) "ফোল্ডার বাছুন" else "অন্য ফোল্ডার বাছুন", true) {
            treeLauncher.launch(null)
        }, lpTop(12))
        if (t != null) {
            c.addView(btn("এখনই ব্যাকআপ", false) { doBackup() }, lpTop(8))
            c.addView(btn("ফোল্ডার থেকে ফেরত আনুন", false) {
                AlertDialog.Builder(this)
                    .setMessage("এখনকার চ্যাট ও নিয়ম ফোল্ডারের ডেটা দিয়ে বদলে যাবে। এগোবেন?")
                    .setNegativeButton("না", null)
                    .setPositiveButton("ফেরত আনুন") { _, _ -> doRestore() }
                    .show()
            }, lpTop(8))
        }
    }

    private fun onFolderPicked(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: Throwable) {
        }
        Thread {
            val has = try { Backup.hasBackup(this, uri) } catch (_: Throwable) { false }
            runOnUiThread {
                if (has) {
                    AlertDialog.Builder(this)
                        .setTitle("আগের ব্যাকআপ পাওয়া গেছে")
                        .setMessage("এই ফোল্ডারে আগের ডেটা আছে। ফেরত আনবেন? নাকি এখানে নতুন ব্যাকআপ রাখবেন? (তাতে পুরোনো ব্যাকআপ বদলে যাবে)")
                        .setPositiveButton("ফেরত আনুন") { _, _ ->
                            Backup.setTree(this, uri)
                            doRestore()
                        }
                        .setNeutralButton("নতুন ব্যাকআপ রাখুন") { _, _ ->
                            Backup.setTree(this, uri)
                            doBackup()
                        }
                        .setNegativeButton("বাতিল", null)
                        .show()
                } else {
                    Backup.setTree(this, uri)
                    doBackup()
                }
            }
        }.start()
    }

    private fun doBackup() {
        Thread {
            val n = try { Backup.backupNow(this) } catch (_: Throwable) { 0 }
            runOnUiThread {
                toast(if (n > 0) "ব্যাকআপ হয়েছে ✅ ($n টি ফাইল)" else "ব্যাকআপ করা যায়নি")
                render()
            }
        }.start()
    }

    private fun doRestore() {
        Thread {
            val n = try { Backup.restore(this) } catch (_: Throwable) { 0 }
            runOnUiThread {
                if (n <= 0) {
                    toast("কিছু ফেরত আনা যায়নি")
                    render()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("ফেরত এসেছে ✅")
                        .setMessage("$n টি ফাইল ফেরত এসেছে। অ্যাপ এখন বন্ধ হবে, আবার খুলুন। API ব্যবহারে সেটিংসে পাসওয়ার্ড দিয়ে খুলতে হবে।")
                        .setCancelable(false)
                        .setPositiveButton("ঠিক আছে") { _, _ ->
                            android.os.Process.killProcess(android.os.Process.myPid())
                        }
                        .show()
                }
            }
        }.start()
    }
}
