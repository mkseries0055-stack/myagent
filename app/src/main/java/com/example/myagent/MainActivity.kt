package com.example.myagent

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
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

class MainActivity : AppCompatActivity() {

    private val bg = Color.parseColor("#0B1220")
    private val card = Color.parseColor("#111827")
    private val cyan = Color.parseColor("#22D3EE")
    private val gray = Color.parseColor("#9CA3AF")
    private val userBubble = Color.parseColor("#155E75")
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var list: ListView
    private lateinit var input: EditText
    private lateinit var sendBtn: TextView
    private lateinit var emptyView: View
    private lateinit var scrim: View
    private lateinit var drawer: LinearLayout
    private lateinit var drawerChats: LinearLayout
    private lateinit var robotSwitch: Switch
    private val adapter = ChatAdapter()
    private var drawerOpen = false
    private var drawerW = 0
    private var updatingSwitch = false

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
                setPadding(dp(14), dp(8), dp(14), dp(8))
                layoutParams = AbsListView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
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
                    maxWidth = (resources.displayMetrics.widthPixels * 0.8f).toInt()
                    background = GradientDrawable().apply {
                        setColor(userBubble)
                        cornerRadius = dp(22).toFloat()
                    }
                    setPadding(dp(16), dp(11), dp(16), dp(11))
                    setTextIsSelectable(true)
                })
            } else {
                row.gravity = Gravity.START
                row.addView(TextView(this@MainActivity).apply {
                    text = m.text
                    textSize = 16f
                    setTextColor(Color.WHITE)
                    setLineSpacing(0f, 1.25f)
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                    setTextIsSelectable(true)
                })
            }
            return row
        }
    }

    private fun circleBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 20f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(card)
        }
        layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        setOnClickListener { onClick() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        ChatStore.ensureLoaded(this)

        val root = FrameLayout(this).apply { setBackgroundColor(bg) }
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // ওপরের দুটি গোল বাটন
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(6))
        }
        top.addView(circleBtn("☰") { openDrawer() })
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        top.addView(circleBtn("✎") { ChatStore.newChat(this) })
        page.addView(top)

        // মেসেজের তালিকা
        val body = FrameLayout(this)
        list = ListView(this).apply {
            divider = null
            dividerHeight = 0
            adapter = this@MainActivity.adapter
            transcriptMode = ListView.TRANSCRIPT_MODE_ALWAYS_SCROLL
            setSelector(android.R.color.transparent)
            clipToPadding = false
            setPadding(0, 0, 0, dp(8))
        }
        body.addView(list, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        emptyView = CyberOrb(this)
        body.addView(emptyView, FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER))
        page.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // নিচের বড় গোল ইনপুট
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            background = GradientDrawable().apply {
                setColor(card)
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), Color.parseColor("#1F2937"))
            }
            setPadding(dp(18), dp(6), dp(8), dp(8))
        }
        input = EditText(this).apply {
            hint = "মেসেজ লিখুন…"
            setHintTextColor(Color.parseColor("#6B7280"))
            setTextColor(Color.WHITE)
            textSize = 16f
            background = null
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            maxLines = 5
            setPadding(0, dp(10), dp(8), dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { updateSend() }
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            })
        }
        box.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sendBtn = TextView(this).apply {
            text = "➤"
            textSize = 20f
            gravity = Gravity.CENTER
            setOnClickListener { send() }
        }
        box.addView(sendBtn, LinearLayout.LayoutParams(dp(42), dp(42)))
        page.addView(box, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(12), dp(6), dp(12), dp(12)) })

        root.addView(page, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // বাম দিকের মেনু
        drawerW = minOf(dp(300), (resources.displayMetrics.widthPixels * 0.82f).toInt())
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
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun drawerRow(label: String, color: Int, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 16f
            setTextColor(color)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(20), dp(14), dp(20), dp(14))
            setOnClickListener { onClick() }
        }

    private fun buildDrawer() {
        drawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(card)
            setPadding(0, statusBarHeight() + dp(12), 0, dp(12))
            isClickable = true
        }
        drawer.addView(drawerRow("✎  নতুন চ্যাট", cyan) {
            ChatStore.newChat(this)
            closeDrawer()
        })

        drawerChats = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        drawer.addView(
            ScrollView(this).apply { addView(drawerChats) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        val line = View(this)
        line.setBackgroundColor(Color.parseColor("#1F2937"))
        drawer.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        val robotRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        robotRow.addView(TextView(this).apply {
            text = "রোবট"
            textSize = 16f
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

        drawer.addView(drawerRow("অনুমতি", Color.WHITE) {
            if (Settings.canDrawOverlays(this)) toast("অনুমতি দেওয়া আছে ✅") else askOverlay()
        })
        drawer.addView(drawerRow("এই চ্যাট মুছুন", Color.parseColor("#F87171")) { confirmDelete() })
    }

    private fun populateChats() {
        drawerChats.removeAllViews()
        for ((id, title) in ChatStore.summaries()) {
            drawerChats.addView(drawerRow(title, gray) {
                ChatStore.open(this, id)
                closeDrawer()
            })
        }
    }

    private fun openDrawer() {
        hideKeyboard()
        populateChats()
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
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshSwitch()
    }

    private fun updateSend() {
        val has = input.text.toString().trim().isNotEmpty()
        sendBtn.setTextColor(if (has) Color.parseColor("#0B1220") else Color.parseColor("#6B7280"))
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
        list.post { if (adapter.count > 0) list.setSelection(adapter.count - 1) }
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

    private fun send() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) return
        if (ChatStore.waiting) {
            toast("একটু অপেক্ষা করুন")
            return
        }
        if (Brain.isTask(t)) {
            if (!Settings.canDrawOverlays(this)) {
                askOverlay()
                return
            }
            input.setText("")
            hideKeyboard()
            AgentService.start(this, t)
            moveTaskToBack(true)
        } else {
            input.setText("")
            Agent.handle(this, t, false) { }
        }
    }

    private fun confirmDelete() {
        AlertDialog.Builder(this)
            .setMessage("এই চ্যাট মুছবেন?")
            .setNegativeButton("না", null)
            .setPositiveButton("মুছুন") { _, _ ->
                ChatStore.deleteCurrent(this)
                closeDrawer()
            }
            .show()
    }
}
