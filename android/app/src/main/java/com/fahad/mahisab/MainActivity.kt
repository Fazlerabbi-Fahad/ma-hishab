package com.fahad.mahisab

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : Activity() {

    companion object {
        private const val REQ_SPEECH = 1001
        private const val PREFS = "hisab"
        private const val KEY_URL = "server_url"
    }

    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private lateinit var prefs: SharedPreferences

    private val entries = mutableListOf<Entry>()
    private lateinit var adapter: EntryAdapter
    private lateinit var totalView: TextView
    private lateinit var statusView: TextView
    private lateinit var emptyView: TextView

    /** The input box that the current voice recording should fill. */
    private var speechTarget: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE)

        totalView = findViewById(R.id.total)
        statusView = findViewById(R.id.status)
        emptyView = findViewById(R.id.empty)

        adapter = EntryAdapter(this, entries) { confirmDelete(it) }
        findViewById<ListView>(R.id.list).adapter = adapter

        findViewById<Button>(R.id.addButton).setOnClickListener { showAddDialog() }
        statusView.setOnClickListener { load() } // tap to retry

        // Hidden setting: long-press the title to change the server link
        findViewById<TextView>(R.id.title).setOnLongClickListener {
            askForUrl(); true
        }

        if (serverUrl().isEmpty()) askForUrl() else load()
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
    }

    // ---------------------------------------------------------------- server link

    private fun serverUrl(): String =
        (prefs.getString(KEY_URL, null) ?: BuildConfig.DEFAULT_URL).trim()

    private fun api() = Api(serverUrl())

    private fun askForUrl() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            val current = serverUrl()
            setText(if (current.isEmpty()) "https://" else current)
            setSelection(text.length)
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = FrameLayout(this).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }

        AlertDialog.Builder(this)
            .setTitle("সার্ভারের লিংক দিন")
            .setMessage("Server link, e.g. https://ma-hisab.onrender.com")
            .setView(box)
            .setCancelable(false)
            .setPositiveButton("ঠিক আছে") { _, _ ->
                var url = input.text.toString().trim().trimEnd('/')
                if (!url.startsWith("http")) url = "https://$url"
                prefs.edit().putString(KEY_URL, url).apply()
                load()
            }
            .show()
    }

    // ---------------------------------------------------------------- list

    private fun load() {
        if (serverUrl().isEmpty()) { askForUrl(); return }
        statusView.text = "লোড হচ্ছে...\n(প্রথমবার একটু সময় লাগতে পারে)"
        statusView.visibility = View.VISIBLE
        emptyView.visibility = View.GONE

        io.execute {
            try {
                val list = api().list()
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    entries.clear()
                    entries.addAll(list)
                    statusView.visibility = View.GONE
                    refresh()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    statusView.text = "📶\nইন্টারনেট সংযোগ পাওয়া যায়নি।\nআবার চেষ্টা করতে এখানে চাপুন।"
                    statusView.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun refresh() {
        adapter.notifyDataSetChanged()
        val total = entries.sumOf { it.amount ?: 0.0 }
        totalView.text = "মোট দেওয়া: " + Bangla.taka(total)
        emptyView.visibility =
            if (entries.isEmpty() && statusView.visibility != View.VISIBLE) View.VISIBLE else View.GONE
    }

    private fun confirmDelete(entry: Entry) {
        AlertDialog.Builder(this)
            .setMessage("${entry.name} — ${entry.displayAmount()}\n\nএটা মুছে ফেলবেন?")
            .setPositiveButton("হ্যাঁ, মুছুন") { _, _ ->
                io.execute {
                    try {
                        api().delete(entry.id)
                        runOnUiThread {
                            entries.remove(entry)
                            refresh()
                        }
                    } catch (e: Exception) {
                        runOnUiThread { toast("মুছা যায়নি, আবার চেষ্টা করুন।") }
                    }
                }
            }
            .setNegativeButton("না", null)
            .show()
    }

    // ---------------------------------------------------------------- add form

    private fun showAddDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_add, null)
        val dateInput = view.findViewById<EditText>(R.id.inputDate)
        val nameInput = view.findViewById<EditText>(R.id.inputName)
        val amountInput = view.findViewById<EditText>(R.id.inputAmount)
        val msg = view.findViewById<TextView>(R.id.formMsg)
        val save = view.findViewById<Button>(R.id.save)

        dateInput.setText(Bangla.today())

        view.findViewById<Button>(R.id.micDate).setOnClickListener { listen(dateInput) }
        view.findViewById<Button>(R.id.micName).setOnClickListener { listen(nameInput) }
        view.findViewById<Button>(R.id.micAmount).setOnClickListener { listen(amountInput) }

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(view)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }

        view.findViewById<Button>(R.id.cancel).setOnClickListener { dialog.dismiss() }

        save.setOnClickListener {
            val date = dateInput.text.toString().trim().ifEmpty { Bangla.today() }
            val name = nameInput.text.toString().trim()
            val amountText = amountInput.text.toString().trim()

            msg.setTextColor(Color.parseColor("#C62828"))
            if (name.isEmpty()) { msg.text = "কার কাছে দিয়েছেন, সেটা বলুন।"; return@setOnClickListener }
            if (amountText.isEmpty()) { msg.text = "কত টাকা দিয়েছেন, সেটা বলুন।"; return@setOnClickListener }

            save.isEnabled = false
            msg.setTextColor(Color.parseColor("#1B7F5A"))
            msg.text = "সেভ হচ্ছে..."

            io.execute {
                try {
                    val saved = api().add(date, name, amountText, Bangla.parseAmount(amountText))
                    runOnUiThread {
                        entries.add(0, saved)
                        statusView.visibility = View.GONE
                        refresh()
                        dialog.dismiss()
                        toast("যোগ হয়েছে ✓")
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        msg.setTextColor(Color.parseColor("#C62828"))
                        msg.text = e.message ?: "সেভ হয়নি। ইন্টারনেট দেখুন।"
                        save.isEnabled = true
                    }
                }
            }
        }

        dialog.show()
    }

    // ---------------------------------------------------------------- voice (Bangla)

    private fun listen(target: EditText) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "বলুন...")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        speechTarget = target
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_SPEECH)
        } catch (e: ActivityNotFoundException) {
            toast("Google ভয়েস টাইপিং পাওয়া যায়নি। Google অ্যাপ ইনস্টল/আপডেট করুন।")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_SPEECH) return

        val target = speechTarget ?: return
        speechTarget = null
        if (resultCode != RESULT_OK) return

        val heard = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            ?.trim()?.trimEnd('।', '.') ?: return

        if (target.id == R.id.inputAmount) {
            val n = Bangla.parseAmount(heard)
            target.setText(if (n != null) Bangla.toBn(Bangla.plain(n)) else heard)
        } else {
            target.setText(heard)
        }
        target.setSelection(target.text.length)
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
