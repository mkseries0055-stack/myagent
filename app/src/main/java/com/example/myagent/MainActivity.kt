package com.example.myagent

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import kotlin.system.exitProcess

class MainActivity : AppCompatActivity() {

    private val bg = Color.parseColor("#0B1220")
    private val card = Color.parseColor("#111827")
    private val cyan = Color.parseColor("#22D3EE")
    private val gray = Color.parseColor("#9CA3AF")
    private val userBubble = Color.parseColor("#155E75")
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var list: ListView
    private lateinit var input: EditText
    private lateinit var sendBtn: FrameLayout
    private lateinit var sendIcon: PathIcon
    private lateinit var emptyView: View
    private lateinit var downBtn: View
    private lateinit var projLabel: TextView
    private lateinit var modelPill: TextView
    private lateinit var scrim: View
    private lateinit var drawer: LinearLayout
    private lateinit var drawerList: LinearLayout
    private lateinit var robotSwitch: Switch
    private lateinit var dangerRow: TextView
    private val adapter = ChatAdapter()
    private var drawerOpen = false
    private var drawerW = 0
    private var updatingSwitch = false
    private var lastCount = -1
    private var lastKey = -1L

    private val storeListener: () -> Unit = { runOnUiThread { refreshChat() } }

    private val notifLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun toast(t: String) {
        Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    }

    private inner class ChatAdapter : BaseAdapter() {
        var msgs: List<Msg> = emptyList()
        var typing = false

        override fun getCount(): Int = msgs.size + (if (typing) 1 else 0)
        override fun getItem(position: Int): Any = position
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(10), dp(16), dp(10))
                layoutParams = AbsListView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val wrap = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            if (position >= msgs.size) {
                row.gravity = Gravity.START
                row.addView(DotsView(this@MainActivity), LinearLayout.LayoutParams(dp(64), dp(32)))
                return row
            }
            val m = msgs[position]
            if (m.role == "u") {
                row.gravity = Gravity.END
                row.addView(TextView(this@MainActivity).apply {
                    text = m.text
                    textSize = 16f
                    setTextColor(Color.WHITE)
                    maxWidth = (resources.displayMetrics.widthPixels * 0.78f).toInt()
                    background = GradientDrawable().apply {
                        setColor(userBubble)
                        cornerRadius = dp(22).toFloat()
                    }
                    setPadding(dp(16), dp(11), dp(16), dp(11))
                    setTextIsSelectable(true)
                }, wrap)
            } else {
                row.gravity = Gravity.START
                row.addView(TextView(this@MainActivity).apply {
                    text = m.text
                    textSize = 16f
                    setTextColor(Color.WHITE)
                    setLineSpacing(0f, 1.3f)
                    setTextIsSelectable(true)
                }, wrap)
            }
            return row
        }
    }

    private fun circleBtn(path: String, onClick: () -> Unit): FrameLayout = FrameLayout(this).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(card)
        }
        val ic = lineIcon(this@MainActivity, path, Color.WHITE, 22)
        addView(ic, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
        setOnClickListener { onClick() }
    }

    private fun installCrashLogger() {
        val crashFile = File(filesDir, "crash.txt")
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            try {
                crashFile.writeText(e.stackTraceToString())
            } catch (_: Throwable) {
            }
            android.os.Process.killProcess(android.os.Process.myPid())
            exitProcess(10)
        }
    }

    private fun showLastCrash() {
        val f = File(filesDir, "crash.txt")
        if (!f.exists()) return
        val text = try { f.readText().take(1600) } catch (_: Throwable) { "" }
        f.delete()
        if (text.isNotEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("আগের বার ক্র্যাশ হয়েছিল")
                .setMessage(text)
                .setPositiveButton("ঠিক আছে", null)
                .show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashLogger()
        window.statusBarColor = bg
        window.navigationBarColor = bg
        ChatStore.ensureLoaded(this)

        val root = FrameLayout(this).apply { setBackgroundColor(bg) }
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // ওপরের বার: মেনু, মাঝে (প্রজেক্টের নাম + মডেলের নাম), নতুন প্রজেক্ট
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(6))
        }
        top.addView(circleBtn(Ic.MENU) { openDrawer() })

        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        projLabel = TextView(this).apply {
            textSize = 12f
            setTextColor(gray)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        modelPill = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(cyan)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#1F2937"))
            }
            setPadding(dp(14), dp(6), dp(14), dp(6))
            setOnClickListener { pickModel() }
        }
        center.addView(projLabel, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        center.addView(modelPill, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(2) })
        top.addView(center, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(circleBtn(Ic.FOLDER_PLUS) { newProjectDialog() })
        page.addView(top)

        // মেসেজের তালিকা (↓ বাটন আগে তৈরি, যাতে স্ক্রল-লিসেনার ক্র্যাশ না করে)
        val body = FrameLayout(this)
        downBtn = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(card)
                setStroke(dp(1), Color.parseColor("#1F2937"))
            }
            addView(
                lineIcon(this@MainActivity, Ic.DOWN, Color.WHITE, 22),
                FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
            )
            visibility = View.GONE
            setOnClickListener {
                if (adapter.count > 0) list.smoothScrollToPosition(adapter.count - 1)
            }
        }
        list = ListView(this).apply {
            divider = null
            dividerHeight = 0
            adapter = this@MainActivity.adapter
            setSelector(android.R.color.transparent)
            clipToPadding = false
            setPadding(0, dp(4), 0, dp(8))
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(v: AbsListView?, s: Int) {}
                override fun onScroll(v: AbsListView?, first: Int, visible: Int, total: Int) {
                    val atBottom = total == 0 || first + visible >= total
                    downBtn.visibility = if (atBottom) View.GONE else View.VISIBLE
                }
            })
        }
        body.addView(list, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        emptyView = CyberOrb(this)
        body.addView(emptyView, FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER))
        body.addView(downBtn, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.BOTTOM or Gravity.END).apply {
            setMargins(0, 0, dp(16), dp(12))
        })
        page.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // নিচের ইনপুট বক্স: ওপরে লেখা, নিচে ডানে Send
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(card)
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), Color.parseColor("#1F2937"))
            }
            setPadding(dp(18), dp(8), dp(10), dp(10))
        }
        sendIcon = PathIcon(Ic.SEND, Color.parseColor("#6B7280"), 2.2f)
        sendBtn = FrameLayout(this).apply {
            val iv = ImageView(this@MainActivity).apply { setImageDrawable(sendIcon) }
            addView(iv, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            setOnClickListener { send() }
        }
        input = EditText(this).apply {
            hint = "মেসেজ লিখুন…"
            setHintTextColor(Color.parseColor("#6B7280"))
            setTextColor(Color.WHITE)
            textSize = 16f
            background = null
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 1
            maxLines = 6
            setPadding(0, dp(10), dp(8), dp(6))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { updateSend() }
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            })
        }
        box.addView(input, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bottom.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bottom.addView(sendBtn, LinearLayout.LayoutParams(dp(42), dp(42)))
        box.addView(bottom)
        page.addView(box, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(12), dp(6), dp(12), dp(12)) })

        root.addView(page, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // বাম দিকের মেনু
        drawerW = minOf(dp(310), (resources.displayMetrics.widthPixels * 0.84f).toInt())
        scrim = View(this).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            visibility = View.GONE
            setOnClickListener { closeDrawer() }
        }
        root.addView(scrim, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        buildDrawer()
        root.addView(drawer, FrameLayout.LayoutParams(drawerW, ViewGroup.LayoutParams.MATCH_PARENT))
        drawer.translationX = -drawerW.toFloat()

        setContentView(root)
        updateSend()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawerOpen) {
                    closeDrawer()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        showLastCrash()
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun navRow(
        iconPath: String,
        label: String,
        selected: Boolean,
        onLong: (() -> Unit)?,
        onClick: () -> Unit
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(13), dp(16), dp(13))
            if (selected) {
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1F2937"))
                    cornerRadius = dp(12).toFloat()
                }
            }
            setOnClickListener { onClick() }
            if (onLong != null) {
                setOnLongClickListener {
                    onLong()
                    true
                }
            }
        }
        row.addView(lineIcon(this, iconPath, if (selected) cyan else gray, 20))
        row.addView(TextView(this).apply {
            text = label
            textSize = 15f
            setTextColor(if (selected) cyan else Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(14), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(10), dp(2), dp(10), dp(2)) }
        return row
    }

    private fun plainRow(label: String, color: Int, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 15f
            setTextColor(color)
            setPadding(dp(26), dp(14), dp(20), dp(14))
            setOnClickListener { onClick() }
        }

    private fun buildDrawer() {
        drawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(card)
            setPadding(0, statusBarHeight() + dp(12), 0, dp(10))
            isClickable = true
        }

        drawerList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        drawer.addView(
            ScrollView(this).apply { addView(drawerList) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        val line = View(this)
        line.setBackgroundColor(Color.parseColor("#1F2937"))
        drawer.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        val robotRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(26), dp(8), dp(20), dp(8))
        }
        robotRow.addView(TextView(this).apply {
            text = "রোবট"
            textSize = 15f
            setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        robotSwitch = Switch(this).apply {
            val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            trackTintList = ColorStateList(states, intArrayOf(cyan, Color.parseColor("#4B5563")))
            thumbTintList = ColorStateList(states, intArrayOf(Color.WHITE, Color.WHITE))
            setOnCheckedChangeListener { _, c -> if (!updatingSwitch) setRobot(c) }
        }
        robotRow.addView(robotSwitch)
        drawer.addView(robotRow)

        drawer.addView(plainRow("সেটিংস", Color.WHITE) {
            closeDrawer()
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        drawer.addView(plainRow("অনুমতি", Color.WHITE) {
            if (Settings.canDrawOverlays(this)) toast("অনুমতি দেওয়া আছে ✅") else askOverlay()
        })
        dangerRow = plainRow("", Color.parseColor("#F87171")) { confirmDanger() }
        drawer.addView(dangerRow)
    }

    private fun populateDrawer() {
        drawerList.removeAllViews()
        val cur = ChatStore.currentId()

        drawerList.addView(navRow(Ic.CHAT, "সাধারণ চ্যাট", cur == ChatStore.GENERAL_ID, null) {
            ChatStore.openGeneral(this)
            closeDrawer()
        })

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(26), dp(18), dp(14), dp(4))
        }
        header.addView(TextView(this).apply {
            text = "প্রজেক্টস"
            textSize = 12f
            setTextColor(gray)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(FrameLayout(this).apply {
            addView(
                lineIcon(this@MainActivity, Ic.PLUS, cyan, 20),
                FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
            )
            setOnClickListener { newProjectDialog() }
        }, LinearLayout.LayoutParams(dp(36), dp(36)))
        drawerList.addView(header)

        val projects = ChatStore.projectList()
        for ((id, title) in projects) {
            drawerList.addView(navRow(Ic.FOLDER, title, cur == id, { projectOptions(id, title) }) {
                ChatStore.openProject(this, id)
                closeDrawer()
            })
        }
        if (projects.isEmpty()) {
            drawerList.addView(TextView(this).apply {
                text = "গুরুত্বপূর্ণ কাজের জন্য আলাদা প্রজেক্ট বানান"
                textSize = 12f
                setTextColor(Color.parseColor("#6B7280"))
                setPadding(dp(26), dp(6), dp(20), dp(6))
            })
        }

        dangerRow.text =
            if (ChatStore.currentIsProject()) "এই প্রজেক্ট মুছুন" else "চ্যাট পরিষ্কার করুন"
    }

    private fun openDrawer() {
        hideKeyboard()
        populateDrawer()
        refreshSwitch()
        scrim.alpha = 0f
        scrim.visibility = View.VISIBLE
        scrim.animate().alpha(1f).setDuration(200).start()
        drawer.animate().translationX(0f).setDuration(220).start()
        drawerOpen = true
    }

    private fun closeDrawer() {
        drawerOpen = false
        scrim.animate().alpha(0f).setDuration(180).withEndAction { scrim.visibility = View.GONE }.start()
        drawer.animate().translationX(-drawerW.toFloat()).setDuration(200).start()
    }

    override fun onStart() {
        super.onStart()
        ChatStore.addListener(storeListener)
        refreshChat()
    }

    override fun onStop() {
        ChatStore.removeListener(storeListener)
        Backup.runIfConfigured(this)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshSwitch()
        refreshModel()
    }

    private fun refreshModel() {
        val a = ApiStore.active(this)
        modelPill.text = if (a != null) "● ${a.model}  ⌄" else "API যোগ করুন"
    }

    private fun pickModel() {
        val l = ApiStore.list(this)
        if (l.isEmpty()) {
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }
        val names = l.map { "${it.name}  —  ${it.model}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("মডেল বাছুন")
            .setItems(names) { _, i ->
                ApiStore.setActive(this, l[i].id)
                refreshModel()
            }
            .show()
    }

    private fun updateSend() {
        val has = input.text.toString().trim().isNotEmpty()
        sendIcon.setColor(if (has) Color.parseColor("#0B1220") else Color.parseColor("#6B7280"))
        sendBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (has) cyan else Color.parseColor("#1F2937"))
        }
    }

    private fun refreshChat() {
        adapter.msgs = ChatStore.messages()
        adapter.typing = ChatStore.waiting
        adapter.notifyDataSetChanged()
        emptyView.visibility =
            if (adapter.msgs.isEmpty() && !adapter.typing) View.VISIBLE else View.GONE
        if (ChatStore.currentIsProject()) {
            projLabel.text = ChatStore.currentTitle()
            projLabel.visibility = View.VISIBLE
        } else {
            projLabel.visibility = View.GONE
        }
        val key = ChatStore.currentId()
        if (adapter.count != lastCount || key != lastKey) {
            lastCount = adapter.count
            lastKey = key
            list.post { if (adapter.count > 0) list.setSelection(adapter.count - 1) }
        }
    }

    private fun refreshSwitch() {
        updatingSwitch = true
        robotSwitch.isChecked = AgentService.running
        updatingSwitch = false
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(input.windowToken, 0)
    }

    private fun askOverlay() {
        AlertDialog.Builder(this)
            .setMessage("রোবট ভাসাতে \"অন্য অ্যাপের ওপরে দেখানো\" অনুমতি দিন।")
            .setNegativeButton("পরে", null)
            .setPositiveButton("অনুমতি দিন") { _, _ ->
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
            }
            .show()
    }

    private fun setRobot(want: Boolean) {
        if (want && !Settings.canDrawOverlays(this)) {
            refreshSwitch()
            askOverlay()
            return
        }
        if (want) AgentService.start(this) else AgentService.stop(this)
        handler.postDelayed({ refreshSwitch() }, 600)
    }

    // ফোন চালানোর ক্ষমতা আসার আগ পর্যন্ত সব মেসেজ সরাসরি AI-র কাছে যায়
    private fun send() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) return
        if (ChatStore.waiting) {
            toast("একটু অপেক্ষা করুন")
            return
        }
        input.setText("")
        Agent.handle(this, t, false) { }
    }

    private fun nameDialog(title: String, initial: String, positive: String, onOk: (String) -> Unit) {
        val et = EditText(this).apply {
            setText(initial)
            setSingleLine(true)
            setSelectAllOnFocus(true)
        }
        val holder = FrameLayout(this).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(et)
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(holder)
            .setNegativeButton("বাতিল", null)
            .setPositiveButton(positive) { _, _ -> onOk(et.text.toString()) }
            .show()
    }

    private fun newProjectDialog() {
        nameDialog("নতুন প্রজেক্ট", "", "তৈরি করুন") { name ->
            ChatStore.newProject(this, name)
            if (drawerOpen) closeDrawer()
        }
    }

    private fun projectOptions(id: Long, title: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(arrayOf("নাম বদলান", "মুছুন")) { _, which ->
                if (which == 0) {
                    nameDialog("নাম বদলান", title, "ঠিক আছে") { n ->
                        ChatStore.renameProject(this, id, n)
                        populateDrawer()
                    }
                } else {
                    AlertDialog.Builder(this)
                        .setMessage("\"$title\" প্রজেক্ট মুছবেন? ভেতরের সব মেসেজ চলে যাবে।")
                        .setNegativeButton("না", null)
                        .setPositiveButton("মুছুন") { _, _ ->
                            ChatStore.deleteProject(this, id)
                            populateDrawer()
                        }
                        .show()
                }
            }
            .show()
    }

    private fun confirmDanger() {
        val project = ChatStore.currentIsProject()
        AlertDialog.Builder(this)
            .setMessage(
                if (project) "এই প্রজেক্ট মুছবেন? ভেতরের সব মেসেজ চলে যাবে।"
                else "সাধারণ চ্যাটের সব মেসেজ মুছবেন?"
            )
            .setNegativeButton("না", null)
            .setPositiveButton("মুছুন") { _, _ ->
                if (project) ChatStore.deleteProject(this, ChatStore.currentId())
                else ChatStore.clearGeneral(this)
                closeDrawer()
            }
            .show()
    }
}
