package com.lemparteks.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Lempar Teks.
 *
 * Tampilan mengikuti referensi user: latar abu terang, kartu putih membulat,
 * tombol utama biru, tombol sekunder abu-biru, ikon di tile membulat,
 * daftar aksi dengan edit/naik/turun + toggle, dialog "Buka Dengan".
 *
 * Semua layar (Dashboard, Pengaturan, Aksi Baru/Edit, Buka Dengan,
 * konfirmasi, error) adalah state di satu Activity ini. Tidak memakai
 * AlertDialog sama sekali, supaya tidak ada jalur force close dari dialog.
 * Semua klik dibungkus catch Throwable: error jadi pesan, bukan crash.
 * Jika tetap crash, stack trace disimpan dan ditampilkan di Dashboard
 * pada pembukaan berikutnya untuk dikirim ke pengembang.
 */
open class MainActivity : Activity() {

    private lateinit var store: ActionStore
    private var inputText: String = ""
    private var screen: Int = SCREEN_DASHBOARD
    private var editingId: Long = -1L

    /**
     * True jika dibuka lewat share / seleksi teks dari aplikasi lain.
     * Alurnya satu langkah: kartu input (default kosong) dengan grid
     * aksi aktif 2 per baris di bawahnya. Ketik teks, ketuk aksi, selesai.
     * Tanpa tombol GO dan tanpa tombol Batal; Back menutup aplikasi
     * kembali ke aplikasi asal.
     */
    private var shareMode: Boolean = false
    private var processTextMode: Boolean = false
    private var shortcutMode: Boolean = false

    /** Teks/link asli dari share. Input mulai kosong; tombol Gunakan Link mengisinya. */
    private var sharedOriginalText: String = ""
    private var sharedTitle: String = ""
    private var opening: Boolean = false
    private var arrangeId: Long = -1L
    private var translatedText: String = ""
    private var translateToId: Boolean = true
    private var translating: Boolean = false
    private val iconCache = mutableMapOf<String, android.graphics.drawable.Drawable>()

    // Draft form edit, supaya tidak hilang saat pindah ke layar konfirmasi.
    private var draftName: String? = null
    private var draftIcon: String? = null
    private var draftTemplate: String? = null
    private var draftFallback: String? = null
    private var draftTargetPackage: String? = null
    private var draftTargetTouched: Boolean = false

    // Data layar konfirmasi / error.
    private var pendingUrl: String = ""
    private var pendingFallback: String? = null
    private var pendingTargetPackage: String? = null
    private var pendingActionId: Long = -1L
    private var pendingReturn: Int = SCREEN_DASHBOARD
    private var errorMessage: String = ""
    private var errorUrl: String = ""
    private var errorReturn: Int = SCREEN_DASHBOARD

    private val isNight: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private val bg get() = if (isNight) rgb(15, 19, 24) else rgb(238, 241, 245)
    private val card get() = if (isNight) rgb(26, 33, 43) else Color.WHITE
    private val fg get() = if (isNight) rgb(242, 245, 248) else rgb(20, 24, 29)
    private val muted get() = if (isNight) rgb(154, 167, 181) else rgb(104, 112, 124)
    private val primary get() = if (isNight) rgb(38, 96, 176) else rgb(1, 51, 123)
    private val secondary get() = if (isNight) rgb(38, 49, 62) else rgb(226, 232, 241)
    private val tile get() = if (isNight) rgb(38, 49, 62) else rgb(231, 236, 243)
    private val dividerColor get() = if (isNight) rgb(43, 54, 68) else rgb(227, 231, 237)
    private val danger get() = rgb(198, 40, 40)
    private val accentCyan get() = if (isNight) rgb(64, 124, 196) else rgb(11, 74, 158)
    private val borderColor get() = if (isNight) rgb(51, 65, 85) else rgb(203, 214, 228)
    /** Lapisan redup transparan di sekeliling kartu melayang; app asal tetap terlihat. */
    private val scrim get() = Color.TRANSPARENT

    private fun rgb(r: Int, g: Int, b: Int): Int = Color.rgb(r, g, b)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashLogger()
        store = ActionStore(this)
        try {
            store.seedIfNeeded()
        } catch (t: Throwable) {
            // Dashboard tetap harus terbuka walau seed gagal.
        }
        val shared = intentText(intent)
        processTextMode = savedInstanceState?.getBoolean(KEY_PROCESS_TEXT)
            ?: (intent?.action == Intent.ACTION_PROCESS_TEXT)
        shortcutMode = savedInstanceState?.getBoolean(KEY_SHORTCUT)
            ?: (intent?.action == ACTION_SHORTCUT_CARD)
        shareMode = savedInstanceState?.getBoolean(KEY_SHARE_MODE)
            ?: (intent?.action == Intent.ACTION_SEND ||
                intent?.action == Intent.ACTION_PROCESS_TEXT ||
                intent?.action == ACTION_SHORTCUT_CARD)
        sharedOriginalText = savedInstanceState?.getString(KEY_SHARED_ORIGINAL)
            ?: shared ?: ""
        sharedTitle = savedInstanceState?.getString(KEY_SHARED_TITLE)
            ?: intent?.getStringExtra(Intent.EXTRA_SUBJECT)?.trim() ?: ""
        // Share biasa: default kosong, link hanya dipakai jika Gunakan Link ditekan.
        // Seleksi teks: teks terpilih langsung terisi dan bisa diedit.
        inputText = savedInstanceState?.getString(KEY_TEXT)
            ?: when {
                processTextMode -> sharedOriginalText
                shareMode -> TemplateEngine.shareInitialText(sharedOriginalText)
                else -> ""
            }
        screen = savedInstanceState?.getInt(
            KEY_SCREEN,
            if (shareMode) SCREEN_SHARE_INPUT else SCREEN_DASHBOARD
        ) ?: if (shareMode) SCREEN_SHARE_INPUT else SCREEN_DASHBOARD
        editingId = savedInstanceState?.getLong(KEY_EDITING, -1L) ?: -1L
        registerBackCallback()
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_MAIN) {
            shareMode = false
            screen = SCREEN_DASHBOARD
            render()
            return
        }
        if (intent.action == Intent.ACTION_SEND ||
            intent.action == Intent.ACTION_PROCESS_TEXT ||
            intent.action == ACTION_SHORTCUT_CARD
        ) {
            processTextMode = intent.action == Intent.ACTION_PROCESS_TEXT
            shortcutMode = intent.action == ACTION_SHORTCUT_CARD
            sharedOriginalText = intentText(intent) ?: ""
            sharedTitle = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim() ?: ""
            inputText = if (processTextMode) sharedOriginalText
                else TemplateEngine.shareInitialText(sharedOriginalText)
            shareMode = true
            screen = SCREEN_SHARE_INPUT
            render()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TEXT, inputText)
        outState.putInt(KEY_SCREEN, screen)
        outState.putLong(KEY_EDITING, editingId)
        outState.putBoolean(KEY_SHARE_MODE, shareMode)
        outState.putBoolean(KEY_PROCESS_TEXT, processTextMode)
        outState.putBoolean(KEY_SHORTCUT, shortcutMode)
        outState.putString(KEY_SHARED_ORIGINAL, sharedOriginalText)
        outState.putString(KEY_SHARED_TITLE, sharedTitle)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!goBack()) super.onBackPressed()
    }

    /** Android 13+ tidak memanggil onBackPressed; pakai callback resmi. */
    private fun registerBackCallback() {
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) {
                if (!goBack()) finish()
            }
        }
    }

    /** True jika Back ditangani di dalam aplikasi. */
    private fun goBack(): Boolean {
        if (screen == SCREEN_DASHBOARD && arrangeId >= 0) {
            arrangeId = -1L; render(); return true
        }
        return when (screen) {
        SCREEN_SETTINGS -> { screen = SCREEN_DASHBOARD; render(); true }
        SCREEN_EDIT -> { clearDraft(); screen = SCREEN_SETTINGS; render(); true }
        SCREEN_PICK_APP -> { screen = SCREEN_SETTINGS; render(); true }
        // Back dari kartu input share: tutup, kembali ke aplikasi asal.
        SCREEN_SHARE_INPUT -> false
        SCREEN_CONFIRM -> { screen = pendingReturn; render(); true }
        SCREEN_ERROR -> { screen = errorReturn; render(); true }
        else -> false
        }
    }

    private fun render() {
        try {
            when (screen) {
                SCREEN_SETTINGS -> showSettings()
                SCREEN_EDIT -> showEdit()
                SCREEN_SHARE_INPUT -> showShareInput()
                SCREEN_PICK_APP -> showPickApp()
                SCREEN_CONFIRM -> showConfirm()
                SCREEN_ERROR -> showError()
                else -> showDashboard()
            }
        } catch (t: Throwable) {
            // Layar darurat: tampilkan error, jangan force close beruntun.
            val tv = TextView(this).apply {
                text = "Terjadi kesalahan:\n\n${t.javaClass.simpleName}: ${t.message}"
                setTextColor(fg)
                setBackgroundColor(bg)
                setPadding(dp(20), dp(40), dp(20), dp(20))
                textSize = 14f
            }
            setContentView(tv)
        }
    }

    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_CRASH, sw.toString().take(4000))
                    .commit()
            } catch (t: Throwable) {
                // Abaikan, lanjut ke handler bawaan.
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun intentText(intent: Intent?): String? = when (intent?.action) {
        Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(this)?.toString()
            ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
        Intent.ACTION_PROCESS_TEXT ->
            intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        else -> null
    }

    // ================= Dashboard =================

    private fun showDashboard() {
        screen = SCREEN_DASHBOARD
        shareMode = false
        val root = screenRoot(fullBleed = true)
        val content = column().apply { setPadding(dp(16), 0, dp(16), 0) }

        window.statusBarColor = rgb(1, 42, 102)
        window.decorView.systemUiVisibility =
            window.decorView.systemUiVisibility and
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        root.addView(bigHeader(
            "Lempar Teks", "Teksnya di sini, tujuannya di sana", null, "", mono = true
        ))

        crashCard()?.let { content.addView(it, topParams(14)) }

        val inputCard = cardLayout()
        val input = EditText(this).apply {
            setText(inputText)
            setSelection(text.length)
            hint = "Tempel atau ketik teks di sini..."
            setHintTextColor(muted)
            setTextColor(fg)
            textSize = 16f
            gravity = Gravity.TOP or Gravity.START
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, 0, 0, 0)
            minLines = 4
            maxLines = 8
        }
        inputCard.addView(input)
        inputCard.elevation = dp(2).toFloat()
        content.addView(inputCard, topParams(14))

        content.addView(translateBar(input, compact = false))
        val tools = row()
        tools.addView(secondaryButton("Tempel") {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE)
                as ClipboardManager
            val clip = clipboard.primaryClip
            val pasted = if (clip != null && clip.itemCount > 0) {
                clip.getItemAt(0).coerceToText(this)?.toString() ?: ""
            } else {
                ""
            }
            if (pasted.isEmpty()) {
                toast("Clipboard kosong.")
            } else {
                inputText = pasted
                input.setText(inputText)
                input.setSelection(input.text.length)
            }
        }.apply { minimumHeight = dp(38); textSize = 13f },
            weightParams(rightMargin = 10))
        tools.addView(dangerButton("Hapus Teks") {
            inputText = ""
            input.setText("")
        }.apply { minimumHeight = dp(38); textSize = 13f }, weightParams())
        content.addView(tools, topParams(10))

        if (arrangeId >= 0) content.addView(arrangeBar(), topParams(12))
        val grid = actionGrid(SCREEN_DASHBOARD)
        content.addView(grid, topParams(14))
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("hint_arrange", false)) {
            content.addView(bodyText(
                "Tekan lama tile untuk mengatur urutan.", muted, 12f
            ), topParams(8))
            prefs.edit().putBoolean("hint_arrange", true).apply()
        }
        fun refreshGrid() {
            grid.alpha = 1f
        }
        input.addTextChangedListener(simpleWatcher {
            inputText = it
            refreshGrid()
        })
        refreshGrid()

        root.addView(scrollOf(content), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(bottomNav(SCREEN_DASHBOARD), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(16); rightMargin = dp(16); topMargin = dp(10) })
        setContentView(root)
    }

    private fun arrangeBar(): View {
        val bar = row().apply {
            background = rounded(rgb(23, 29, 36), 999)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            gravity = Gravity.CENTER_VERTICAL
        }
        fun arrow(label: String, offset: Int): View =
            bodyText(label, Color.WHITE, 13f).apply {
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                isClickable = true
                setOnClickListener {
                    try { store.swapEnabled(arrangeId, offset); render() }
                    catch (t: Throwable) { toast("Gagal memindah.") }
                }
            }
        bar.addView(arrow("\u2B06 Atas", -2))
        bar.addView(arrow("\u2B05 Kiri", -1))
        bar.addView(arrow("\u27A1 Kanan", 1))
        bar.addView(arrow("\u2B07 Bawah", 2))
        bar.addView(bodyText("\u2713 Selesai", Color.WHITE, 13f).apply {
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            background = gradientOf(intArrayOf(rgb(1,51,123), rgb(27,106,201)), 999)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            isClickable = true
            setOnClickListener { arrangeId = -1L; render() }
        })
        return bar
    }

    private fun translateBar(input: EditText, compact: Boolean): View {
        val wrap = column()
        if (translatedText.isNotBlank()) {
            val resultCard = cardLayout().apply {
                background = gradientOf(
                    intArrayOf(rgb(220, 232, 247), Color.WHITE), 18
                )
            }
            resultCard.addView(bodyText("HASIL TERJEMAHAN", rgb(11,74,158), 11f)
                .apply { setTypeface(Typeface.DEFAULT, Typeface.BOLD) })
            val result = EditText(this).apply {
                setText(translatedText)
                setTextColor(rgb(23,32,43))
                setHintTextColor(rgb(102,114,127))
                textSize = 15f
                setBackgroundColor(Color.TRANSPARENT)
                setPadding(0, dp(6), 0, 0)
                minLines = 1; maxLines = 5
            }
            result.addTextChangedListener(simpleWatcher { translatedText = it })
            resultCard.addView(result)
            wrap.addView(resultCard, topParams(10))
            val acts = row()
            acts.addView(primaryButton("Pakai Hasil Ini") {
                inputText = translatedText
                translatedText = ""
                render()
            }.apply { minimumHeight = dp(38); textSize = 13f },
                weightParams(rightMargin = 8))
            acts.addView(primaryButton("Salin Hasil") {
                copyToClipboard(translatedText); toast("Hasil disalin.")
            }.apply {
                minimumHeight = dp(38); textSize = 13f
                background = gradientOf(
                    intArrayOf(rgb(8,63,58), rgb(15,118,110)), 999
                )
            },
                weightParams(rightMargin = 8))
            acts.addView(primaryButton("Tutup Hasil") {
                translatedText = ""; render()
            }.apply {
                minimumHeight = dp(38); textSize = 13f
                background = gradientOf(
                    intArrayOf(rgb(23,29,36), rgb(61,70,82)), 999
                )
            }, weightParams())
            wrap.addView(acts, topParams(8))
        }
        val tools = row()
        tools.addView(primaryButton(
            if (translateToId) "EN \u2192 ID" else "ID \u2192 EN"
        ) { translateToId = !translateToId; render() }
            .apply {
                minimumHeight = dp(38); textSize = 13f
                background = gradientOf(
                    intArrayOf(rgb(23,29,36), rgb(61,70,82)), 999
                )
            },
            weightParams(rightMargin = 8))
        tools.addView(primaryButton(
            if (translating) "Menerjemahkan..." else "Translate"
        ) { doTranslate(input.text.toString()) }
            .apply { minimumHeight = dp(38); textSize = 13f }, weightParams())
        wrap.addView(tools, topParams(10))
        return wrap
    }

    private fun doTranslate(text: String) {
        if (text.isBlank()) { toast("Ketik teksnya dulu."); return }
        val key = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("deepl_key", "")?.trim().orEmpty()
        if (key.isEmpty()) {
            toast("Isi kunci API DeepL di Pengaturan dulu."); return
        }
        translating = true; render()
        Thread {
            var result: String? = null
            var error = "Gagal menerjemahkan."
            try {
                val host = if (key.endsWith(":fx")) "api-free.deepl.com"
                    else "api.deepl.com"
                val conn = java.net.URL("https://$host/v2/translate")
                    .openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 15000; conn.readTimeout = 20000
                conn.setRequestProperty("Authorization", "DeepL-Auth-Key $key")
                conn.setRequestProperty("Content-Type",
                    "application/x-www-form-urlencoded")
                conn.doOutput = true
                val body = "text=" + java.net.URLEncoder.encode(text, "UTF-8") +
                    "&source_lang=" + (if (translateToId) "EN" else "ID") +
                    "&target_lang=" + (if (translateToId) "ID" else "EN-US")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream
                    else conn.errorStream
                val resp = stream?.bufferedReader()?.readText().orEmpty()
                if (code in 200..299) {
                    val marker = "\"text\":\""
                    val start = resp.indexOf(marker)
                    if (start >= 0) {
                        var i = start + marker.length
                        val sb = StringBuilder()
                        while (i < resp.length) {
                            val c = resp[i]
                            if (c == '\\' && i + 1 < resp.length) {
                                when (resp[i + 1]) {
                                    'n' -> sb.append('\n')
                                    't' -> sb.append('\t')
                                    'r' -> sb.append('\r')
                                    '"' -> sb.append('"')
                                    '\\' -> sb.append('\\')
                                    '/' -> sb.append('/')
                                    'u' -> {
                                        sb.append(resp.substring(i + 2, i + 6)
                                            .toInt(16).toChar()); i += 4
                                    }
                                    else -> sb.append(resp[i + 1])
                                }
                                i += 2
                            } else if (c == '"') break
                            else { sb.append(c); i++ }
                        }
                        result = sb.toString()
                    }
                } else {
                    error = when (code) {
                        401, 403 -> "Kunci API DeepL tidak diterima."
                        429 -> "Batas DeepL tercapai, coba lagi nanti."
                        456 -> "Kuota DeepL bulan ini habis."
                        else -> "DeepL menolak ($code)."
                    }
                }
            } catch (t: Throwable) {
                error = "Tidak ada koneksi internet."
            }
            runOnUiThread {
                translating = false
                if (result != null) translatedText = result!!
                else toast(error)
                render()
            }
        }.start()
    }

    private fun crashCard(): View? {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val log = prefs.getString(KEY_CRASH, null) ?: return null
        val cardView = cardLayout()
        cardView.addView(bodyText("Aplikasi sempat crash. Log terakhir:", danger, 13f)
            .apply { setTypeface(Typeface.DEFAULT, Typeface.BOLD) })
        cardView.addView(bodyText(log.lineSequence().take(6).joinToString("\n"), muted, 11f),
            topParams(6))
        val buttons = row()
        buttons.addView(secondaryButton("Salin log") {
            copyToClipboard(log)
            toast("Log crash disalin. Kirim ke pengembang ya.")
        }, weightParams(rightMargin = 10))
        buttons.addView(secondaryButton("Hapus") {
            prefs.edit().remove(KEY_CRASH).apply()
            render()
        }, weightParams())
        cardView.addView(buttons, topParams(10))
        return cardView
    }

    // ================= Kartu input dari share =================

    /**
     * Langkah pertama saat share dari aplikasi lain: periksa/edit teks dulu
     * di kartu melayang, baru GO menuju daftar aksi. Bukan Dashboard penuh,
     * bukan langsung daftar.
     */
    private fun showShareInput() {
        screen = SCREEN_SHARE_INPUT
        val root = screenRoot(backgroundColor = scrim)
        val cardView = cardLayout(padding = 16, solid = true).apply {
            elevation = 0f
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(
                    view: View, outline: android.graphics.Outline
                ) {
                    outline.setRoundRect(
                        0, 0, view.width, view.height, dp(20).toFloat()
                    )
                }
            }
            background = gradientOf(
                intArrayOf(rgb(61, 70, 82), rgb(122, 134, 148)), 20
            )
        }
        val labelPill = TextView(this).apply {
            text = "LEMPAR TEKS"
            textSize = 13f
            letterSpacing = 0.12f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            background = gradientOf(
                intArrayOf(rgb(23, 29, 36), rgb(61, 70, 82)), 10
            )
            setPadding(dp(12), dp(8), dp(12), dp(8))
            isClickable = true
        }
        cardView.addView(labelPill, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { leftMargin = dp(2) })

        val input = EditText(this).apply {
            setText(inputText)
            setSelection(text.length)
            hint = "Ketik teks yang akan dilempar..."
            setHintTextColor(rgb(102, 114, 127))
            setTextColor(rgb(23, 32, 43))
            textSize = 15f
            gravity = Gravity.TOP or Gravity.START
            background = gradientOf(
                intArrayOf(rgb(220, 232, 247), Color.WHITE), 16
            )
            setPadding(dp(14), dp(14), dp(14), dp(14))
            minimumHeight = dp(64)
            textSize = 16f
            minLines = 1
            maxLines = 5
        }
        labelPill.setOnClickListener {
            try {
                inputText = input.text.toString()
                shareMode = false
                processTextMode = false
                shortcutMode = false
                screen = SCREEN_DASHBOARD
                render()
            } catch (t: Throwable) {
                toast("Gagal membuka Lempar Teks.")
            }
        }
        if (sharedOriginalText.isBlank() && !processTextMode && !shortcutMode) {
            cardView.addView(
                bodyText("Tidak ada teks yang dibagikan.", fg, 14f), topParams(12)
            )
            cardView.addView(primaryButton("Kembali") { finish() }, topParams(14))
            addCenteredCard(root, cardView, onOutsideTap = { finish() })
            setContentView(root)
            return
        }

        cardView.addView(input, topParams(10))
        cardView.addView(translateBar(input, compact = true))

        val shareTextOnly = !processTextMode &&
            TemplateEngine.extractFirstUrl(sharedOriginalText) == null
        if (!processTextMode && !shareTextOnly) {
            val tools = row()
            val sharedUrl = TemplateEngine.extractFirstUrl(sharedOriginalText)
            if (sharedTitle.isNotBlank()) {
                tools.addView(secondaryButton("Gunakan Judul") {
                    inputText = sharedTitle
                    input.setText(inputText)
                    input.setSelection(input.text.length)
                }.apply { minimumHeight = dp(38); textSize = 13f },
                    weightParams(rightMargin = 8))
            }
            if (sharedUrl != null) {
                tools.addView(secondaryButton("Gunakan Link") {
                    // Isi input dengan link dari teks share, jika user memang ingin linknya.
                    inputText = sharedUrl
                    input.setText(inputText)
                    input.setSelection(input.text.length)
                }.apply { minimumHeight = dp(38); textSize = 13f },
                    weightParams(rightMargin = 8))
            }
            tools.addView(dangerButton("Hapus") {
                inputText = ""
                input.setText("")
            }.apply { minimumHeight = dp(38); textSize = 13f }, weightParams())
            cardView.addView(tools, topParams(8))
        }

        val grid = actionGrid(SCREEN_SHARE_INPUT)
        cardView.addView(grid, topParams(10))
        fun refreshGrid() {
            grid.alpha = 1f
        }
        input.addTextChangedListener(simpleWatcher {
            inputText = it
            refreshGrid()
        })
        refreshGrid()

        addCenteredCard(root, cardView, onOutsideTap = { finish() })
        setContentView(root)
    }

    // ================= Grid aksi aktif =================

    /**
     * Aksi aktif sebagai grid 2 per baris, langsung di bawah input.
     * Ketuk aksi = langsung membuka tujuan. Tanpa GO, tanpa langkah picker.
     */
    private fun actionGrid(returnScreen: Int): View {
        val actions = try {
            store.list().filter { it.enabled }
                .sortedWith(compareBy({ it.isQuicklaunch }, { it.sortOrder }))
        } catch (t: Throwable) {
            emptyList()
        }
        if (actions.isEmpty()) {
            val empty = column()
            empty.addView(
                bodyText("Belum ada aksi aktif. Aktifkan atau buat aksi di Pengaturan.", muted, 13f)
            )
            empty.addView(primaryButton("Ke Pengaturan") {
                screen = SCREEN_SETTINGS; render()
            }, topParams(10))
            return empty
        }
        val grid = GridLayout(this).apply { columnCount = 2 }
        for ((index, action) in actions.withIndex()) {
            val tileView = row().apply {
                background = gradientOf(tileColors(action), 20)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                minimumHeight = dp(52)
                isClickable = true
                if (returnScreen == SCREEN_DASHBOARD) {
                    alpha = if (arrangeId >= 0 && arrangeId != action.id) 0.72f else 1f
                    if (arrangeId == action.id) elevation = dp(6).toFloat()
                    setOnLongClickListener {
                        arrangeId = action.id; render(); true
                    }
                }
                setOnClickListener {
                    try {
                        if (returnScreen == SCREEN_DASHBOARD && arrangeId >= 0) {
                            arrangeId = if (arrangeId == action.id) -1L else action.id
                            render()
                        } else if (action.isQuicklaunch) {
                            openQuicklaunch(action, returnScreen)
                        } else if (effectiveText().isBlank()) {
                            val home = TemplateEngine.homeUrl(action.template)
                            if (home == null) {
                                toast("Ketik teksnya dulu.")
                            } else {
                                openUrl(home, action.fallbackUrl, action.id, returnScreen, action.targetPackage)
                            }
                        } else {
                            openAction(action, returnScreen)
                        }
                    } catch (t: Throwable) {
                        toast("Terjadi kesalahan: ${t.javaClass.simpleName}: ${t.message}")
                    }
                }
            }
            tileView.addView(actionIconView(action, 40), fixedParams(40, 40))
            val texts = column()
            texts.addView(bodyText(action.name, Color.WHITE, 14f).apply {
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            texts.gravity = Gravity.CENTER_VERTICAL
            tileView.addView(texts, weightParams(leftMargin = 8))
            grid.addView(tileView, GridLayout.LayoutParams().apply {
                width = 0
                height = GridLayout.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(
                    if (index % 2 == 0) 0 else dp(4), dp(4),
                    if (index % 2 == 0) dp(4) else 0, dp(4)
                )
            })
        }
        return grid
    }

    /** Toggle gambar sendiri: jalur solid, tidak buram. */
    private fun customToggle(initial: Boolean, onChange: (Boolean) -> Unit): View {
        var checked = initial
        val thumb = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
        }
        val track = FrameLayout(this).apply {
            isClickable = true
            contentDescription = "Aktifkan aksi"
        }
        fun renderToggle() {
            track.background = rounded(
                if (checked) rgb(1, 51, 123) else rgb(122, 134, 148), 999
            )
            track.removeAllViews()
            track.addView(thumb, FrameLayout.LayoutParams(dp(26), dp(26)).apply {
                gravity = Gravity.CENTER_VERTICAL or
                    if (checked) Gravity.END else Gravity.START
                leftMargin = dp(3); rightMargin = dp(3)
            })
        }
        track.setOnClickListener {
            try {
                checked = !checked
                renderToggle()
                onChange(checked)
            } catch (t: Throwable) {
                toast("Terjadi kesalahan: ${t.javaClass.simpleName}: ${t.message}")
            }
        }
        renderToggle()
        track.layoutParams = LinearLayout.LayoutParams(dp(54), dp(32))
        return track
    }

    /** Baris aksi: tile ikon, nama, subjudul, kontrol opsional, toggle opsional. */
    private fun actionRow(
        action: CustomAction,
        showControls: Boolean,
        index: Int = 0,
        total: Int = 1,
        onClick: (() -> Unit)? = null
    ): View {
        val rowView = row()
        rowView.setPadding(0, dp(7), 0, dp(7))
        rowView.addView(actionIconView(action, 46), fixedParams(46, 46))

        val texts = column()
        texts.addView(bodyText(action.name, fg, 15f).apply {
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        texts.addView(
            bodyText(
                when {
                    action.isQuicklaunch -> "Quicklaunch"
                    action.isDefault -> "Default"
                    else -> "Custom Action"
                }, muted, 12f
            )
                .apply { maxLines = 1 }
        )
        rowView.addView(texts, weightParams(leftMargin = 12, rightMargin = 8))

        if (showControls) {
            rowView.addView(drawableIconButton(R.drawable.ic_edit, "Edit") {
                editingId = action.id
                clearDraft()
                screen = SCREEN_EDIT
                render()
            }, fixedParams(36, 36))
            rowView.addView(drawableIconButton(R.drawable.ic_chevron_up, "Naik") {
                store.move(action.id, -1); render()
            }.apply {
                isEnabled = index > 0
                alpha = if (index > 0) 1f else 0.55f
            }, fixedParams(36, 36).apply { leftMargin = dp(4) })
            rowView.addView(drawableIconButton(R.drawable.ic_chevron_down, "Turun") {
                store.move(action.id, 1); render()
            }.apply {
                isEnabled = index < total - 1
                alpha = if (index < total - 1) 1f else 0.55f
            }, fixedParams(36, 36).apply { leftMargin = dp(4) })
            val toggle = customToggle(action.enabled) { checked ->
                try {
                    store.setEnabled(action.id, checked)
                } catch (t: Throwable) {
                    toast("Gagal mengubah aksi: ${t.message}")
                }
            }
            rowView.addView(toggle, LinearLayout.LayoutParams(dp(54), dp(32))
                .apply { leftMargin = dp(10) })
        }

        if (onClick != null) {
            rowView.isClickable = true
            rowView.setOnClickListener {
                try {
                    onClick()
                } catch (t: Throwable) {
                    toast("Terjadi kesalahan: ${t.javaClass.simpleName}: ${t.message}")
                }
            }
        }
        return rowView
    }

    // ================= Pengaturan =================

    private fun showSettings() {
        screen = SCREEN_SETTINGS
        shareMode = false
        val root = screenRoot(fullBleed = true)
        val content = column().apply { setPadding(dp(16), 0, dp(16), 0) }

        window.statusBarColor = rgb(1, 42, 102)
        window.decorView.systemUiVisibility =
            window.decorView.systemUiVisibility and
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        root.addView(bigHeader(
            "Pengaturan", "", null, ""
        ))
        val actions = store.list()
        fun sectionCard(
            title: String, subtitle: String, group: List<CustomAction>,
            emptyText: String, button: Button
        ) {
            content.addView(
                bodyText(title, fg, 17f).apply {
                    setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                }, topParams(16)
            )
            content.addView(bodyText(subtitle, muted, 13f), topParams(2))
            val card = cardLayout()
            if (group.isEmpty()) {
                card.addView(bodyText(emptyText, muted, 14f), topParams(12))
            }
            group.forEachIndexed { index, action ->
                if (index > 0) card.addView(divider())
                card.addView(actionRow(
                    action, showControls = true,
                    index = actions.indexOf(action), total = actions.size
                ))
            }
            card.addView(button, topParams(14))
            card.elevation = dp(2).toFloat()
            content.addView(card, topParams(10))
        }
        sectionCard(
            "Open in Actions", "Melempar teks ke tujuan lewat template URL",
            actions.filter { !it.isQuicklaunch }, "Belum ada aksi.",
            primaryButton("Buat Custom Action") {
                editingId = -1L
                clearDraft()
                screen = SCREEN_EDIT
                render()
            }
        )
        sectionCard(
            "Quicklaunch", "Membuka aplikasi langsung, tanpa teks",
            actions.filter { it.isQuicklaunch }, "Belum ada Quicklaunch.",
            primaryButton("Tambah Quicklaunch") {
                screen = SCREEN_PICK_APP
                render()
            }
        )

        val deeplPrefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val deeplTitle = row().apply { gravity = Gravity.CENTER_VERTICAL }
        deeplTitle.addView(bodyText("Terjemahan DeepL", fg, 17f).apply {
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        }, weightParams())
        if (!deeplPrefs.getString("deepl_key", "").isNullOrBlank()) {
            deeplTitle.addView(bodyText("Tersimpan", rgb(21,128,61), 12f)
                .apply { setTypeface(Typeface.DEFAULT, Typeface.BOLD) })
        }
        content.addView(deeplTitle, topParams(16))
        content.addView(bodyText(
            "Kunci API DeepL tersimpan di HP ini saja.", muted, 13f
        ), topParams(2))
        val deeplCard = cardLayout()
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val keyField = plainField("Kunci API DeepL").apply {
            setText(prefs.getString("deepl_key", ""))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        deeplCard.addView(keyField)
        deeplCard.addView(primaryButton(if (deeplPrefs.getString("deepl_key", "").isNullOrBlank()) "Simpan Kunci" else "Perbarui Kunci") {
            prefs.edit().putString("deepl_key", keyField.text.toString().trim())
                .apply()
            toast("Kunci DeepL tersimpan."); render()
        }, topParams(12))
        deeplCard.elevation = dp(2).toFloat()
        content.addView(deeplCard, topParams(10))

        content.addView(
            bodyText("Versi 1.3.52", muted, 12f).apply { gravity = Gravity.CENTER },
            topParams(16)
        )

        root.addView(scrollOf(content), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(bottomNav(SCREEN_SETTINGS), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(16); rightMargin = dp(16); topMargin = dp(10) })
        setContentView(root)
    }

    // ================= Aksi Baru / Edit =================

    /** Ikon aksi: emoji untuk Custom Action, ikon app asli untuk Quicklaunch. */
    private fun actionIconView(action: CustomAction, sizeDp: Int): View {
        if (action.isQuicklaunch && action.packageName != null) {
            try {
                val drawable = iconCache.getOrPut(action.packageName) { packageManager.getApplicationIcon(action.packageName) }
                return ImageView(this).apply {
                    setImageDrawable(drawable)
                    setBackgroundColor(Color.TRANSPARENT)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(dp(2), dp(2), dp(2), dp(2))
                    minimumWidth = dp(sizeDp)
                    minimumHeight = dp(sizeDp)
                }
            } catch (t: Throwable) {
                // App ter-uninstall: jatuh ke emoji roket.
            }
        }
        return iconTile(action.icon, sizeDp)
    }

    /**
     * Quicklaunch: di kartu share dengan teks, teks dilempar ke app tujuan;
     * selain itu app dibuka biasa.
     */
    private fun openQuicklaunch(action: CustomAction, returnScreen: Int) {
        val pkg = action.packageName
        if (pkg == null) {
            toast("Aplikasi tujuan tidak ditemukan.")
            return
        }
        try {
            val launch = packageManager.getLaunchIntentForPackage(pkg)
            if (launch == null) {
                toast("Aplikasi \"${action.name}\" tidak terpasang.")
                return
            }
            startActivity(launch)
            if (shareMode) finish()
        } catch (t: Throwable) {
            toast("Aplikasi \"${action.name}\" tidak bisa dibuka.")
        }
    }

    /** Daftar app terpasang untuk dipilih jadi Quicklaunch. */
    private fun showPickApp() {
        screen = SCREEN_PICK_APP
        val root = screenRoot(fullBleed = true)
        val content = column().apply { setPadding(dp(16), 0, dp(16), 0) }
        window.statusBarColor = rgb(1, 42, 102)
        window.decorView.systemUiVisibility =
            window.decorView.systemUiVisibility and
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        root.addView(bigHeader(
            "Tambah Quicklaunch", "", R.drawable.ic_arrow_back, "Kembali",
            onIcon = { screen = SCREEN_SETTINGS; render() }, iconFirst = true
        ))

        val search = EditText(this).apply {
            hint = "Cari aplikasi..."
            setHintTextColor(muted)
            setTextColor(fg)
            textSize = 15f
            isSingleLine = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(card)
                setStroke(dp(1), borderColor)
            }
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        content.addView(search, topParams(14))

        val listCard = cardLayout()
        val listColumn = column()
        listCard.addView(listColumn)
        listCard.elevation = dp(2).toFloat()
        content.addView(listCard, topParams(10))

        var apps: List<Pair<String, String>> = cachedApps ?: emptyList()

        val initiallySelected = store.list()
            .filter { it.isQuicklaunch }
            .mapNotNull { it.packageName }
            .toSet()
        val sessionAdded = mutableMapOf<String, Long>()
        val doneButton = primaryButton("Selesai") {
            screen = SCREEN_SETTINGS; render()
        }
        fun updateDone() {
            doneButton.text = if (sessionAdded.isEmpty()) "Selesai"
                else "Selesai (${sessionAdded.size} ditambah)"
        }
        fun renderApps(query: String) {
            listColumn.removeAllViews()
            val shown = apps.filter {
                query.isBlank() || it.first.contains(query, ignoreCase = true)
            }
            if (shown.isEmpty()) {
                listColumn.addView(
                    bodyText("Tidak ada aplikasi yang cocok.", muted, 14f), topParams(12)
                )
            }
            for ((label, pkg) in shown) {
                val wasSelected = pkg in initiallySelected
                val justAdded = pkg in sessionAdded
                val alreadyAdded = wasSelected || justAdded
                val rowView = row().apply {
                    setPadding(0, dp(7), 0, dp(7))
                    alpha = if (alreadyAdded) 0.55f else 1f
                    isClickable = !wasSelected
                    if (!wasSelected) {
                        setOnClickListener {
                            try {
                                val existingId = sessionAdded[pkg]
                                if (existingId != null) {
                                    store.delete(existingId)
                                    sessionAdded.remove(pkg)
                                } else {
                                    sessionAdded[pkg] =
                                        store.insertQuicklaunch(label, pkg)
                                }
                                updateDone()
                                renderApps(search.text.toString())
                            } catch (t: Throwable) {
                                toast("Gagal: ${t.message}")
                            }
                        }
                    }
                }
                val fake = CustomAction(
                    id = -1, name = label, icon = "", template = "",
                    fallbackUrl = null, sortOrder = 0, trustedScheme = false,
                    isDefault = false, type = "quicklaunch", packageName = pkg
                )
                rowView.addView(actionIconView(fake, 46), fixedParams(46, 46))
                rowView.addView(
                    bodyText(label, fg, 15f).apply {
                        setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
                    weightParams(leftMargin = 12)
                )
                if (alreadyAdded) {
                    rowView.addView(bodyText("Sudah ditambah \u2713", muted, 12f).apply {
                        setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                        background = rounded(tile, 999)
                        setPadding(dp(10), dp(5), dp(10), dp(5))
                    })
                } else {
                    rowView.addView(bodyText("\uFF0B", primary, 18f).apply {
                        setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                    })
                }
                listColumn.addView(rowView)
                listColumn.addView(divider())
            }
        }
        if (cachedApps == null) {
            listColumn.addView(bodyText("Memuat aplikasi...", muted, 14f), topParams(12))
            Thread {
                val loaded = try {
                    val launchIntent = Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                    packageManager.queryIntentActivities(launchIntent, 0)
                        .filter { it.activityInfo.packageName != packageName }
                        .map {
                            it.loadLabel(packageManager).toString() to
                                it.activityInfo.packageName
                        }
                        .distinctBy { it.second }
                        .sortedBy { it.first.lowercase() }
                } catch (t: Throwable) { emptyList() }
                cachedApps = loaded
                runOnUiThread {
                    if (screen == SCREEN_PICK_APP) {
                        apps = loaded
                        renderApps(search.text.toString())
                    }
                }
            }.start()
        } else {
            renderApps("")
        }
        search.addTextChangedListener(simpleWatcher { renderApps(it) })
        content.addView(doneButton, topParams(14))

        root.addView(scrollOf(content), fillParams())
        setContentView(root)
    }

    /** Edit Quicklaunch: ganti nama atau hapus. */
    private fun showEditQuicklaunch(existing: CustomAction) {
        val root = screenRoot(fullBleed = true)
        val content = column().apply { setPadding(dp(16), 0, dp(16), 0) }
        window.statusBarColor = rgb(1, 42, 102)
        window.decorView.systemUiVisibility =
            window.decorView.systemUiVisibility and
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        root.addView(bigHeader(
            "Edit Quicklaunch", "", R.drawable.ic_arrow_back, "Kembali",
            onIcon = { screen = SCREEN_SETTINGS; render() }, iconFirst = true
        ))

        content.addView(sectionLabel("Nama"), topParams(10))
        val nameCard = cardLayout()
        val nameRow = row()
        nameRow.addView(actionIconView(existing, 56), fixedParams(56, 56))
        val nameField = plainField("Nama quicklaunch").apply {
            setText(existing.name)
        }
        val nameColumn = column()
        nameColumn.addView(nameField)
        nameColumn.addView(divider())
        nameRow.addView(nameColumn, weightParams(leftMargin = 14))
        nameCard.addView(nameRow)
        content.addView(nameCard, topParams(8))

        val saveRow = row()
        saveRow.addView(secondaryButton("Batal") {
            screen = SCREEN_SETTINGS; render()
        }, weightParams(rightMargin = 10))
        saveRow.addView(primaryButton("Simpan") {
            val name = nameField.text.toString().trim()
            if (name.isEmpty()) {
                toast("Nama tidak boleh kosong.")
            } else {
                store.rename(existing.id, name)
                toast("Quicklaunch \"$name\" disimpan.")
                screen = SCREEN_SETTINGS
                render()
            }
        }, weightParams())
        content.addView(saveRow, topParams(14))
        content.addView(dangerButton("Hapus Quicklaunch") {
            store.delete(existing.id)
            toast("Quicklaunch \"${existing.name}\" dihapus.")
            screen = SCREEN_SETTINGS
            render()
        }, topParams(8))

        root.addView(scrollOf(content), fillParams())
        setContentView(root)
    }

    private fun showEdit() {
        screen = SCREEN_EDIT
        val existing = if (editingId >= 0) {
            store.list().firstOrNull { it.id == editingId }
        } else {
            null
        }
        if (editingId >= 0 && existing == null) {
            screen = SCREEN_SETTINGS
            showSettings()
            return
        }
        if (existing != null && existing.isQuicklaunch) {
            showEditQuicklaunch(existing)
            return
        }

        val root = screenRoot(fullBleed = true)
        val content = column().apply { setPadding(dp(16), 0, dp(16), 0) }
        window.statusBarColor = rgb(1, 42, 102)
        window.decorView.systemUiVisibility =
            window.decorView.systemUiVisibility and
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        root.addView(bigHeader(
            if (existing == null) "Aksi Baru" else "Edit Aksi", "",
            R.drawable.ic_arrow_back, "Kembali",
            onIcon = { clearDraft(); screen = SCREEN_SETTINGS; render() },
            iconFirst = true
        ))

        // --- Nama ---
        content.addView(sectionLabel("Nama"), topParams(10))
        val nameCard = cardLayout(padding = 12)
        val nameRow = row()
        var selectedIcon = draftIcon ?: existing?.icon ?: "\uD83D\uDE80"
        val iconButtonView = iconTileButton(selectedIcon, 44)
        val emojiGrid = GridLayout(this).apply {
            columnCount = 7
            visibility = View.GONE
        }
        for (emoji in EMOJI_CHOICES) {
            val btn = iconTileButton(emoji, 40)
            btn.setOnClickListener {
                try {
                    selectedIcon = emoji
                    iconButtonView.text = emoji
                    emojiGrid.visibility = View.GONE
                } catch (t: Throwable) {
                    toast("Terjadi kesalahan: ${t.javaClass.simpleName}: ${t.message}")
                }
            }
            emojiGrid.addView(btn, GridLayout.LayoutParams().apply {
                width = dp(42); height = dp(42)
                setMargins(dp(2), dp(2), dp(2), dp(2))
            })
        }
        iconButtonView.setOnClickListener {
            emojiGrid.visibility =
                if (emojiGrid.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        nameRow.addView(iconButtonView, fixedParams(44, 44))
        val nameField = plainField("Nama aksi, mis. Shopee").apply {
            setText(draftName ?: existing?.name ?: "")
            textSize = 16f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        val nameColumn = column()
        nameColumn.addView(nameField)
        nameColumn.addView(divider())
        nameRow.addView(nameColumn, weightParams(leftMargin = 14))
        nameCard.addView(nameRow)
        nameCard.addView(
            bodyText("Ketuk ikon untuk memilih dari grid.", muted, 12f),
            topParams(8)
        )
        nameCard.addView(emojiGrid, topParams(8))
        content.addView(nameCard, topParams(8))

        // --- Template URL ---
        content.addView(sectionLabel("Template URL"), topParams(10))
        val templateCard = cardLayout(padding = 12)
        val templateField = EditText(this).apply {
            hint = "mis. https://www.youtube.com/results?search_query={encoded}"
            setHintTextColor(muted)
            setTextColor(fg)
            textSize = 15f
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, 0, 0, 0)
            minLines = 1
            maxLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setText(draftTemplate ?: existing?.template ?: "")
        }
        templateCard.addView(templateField)
        templateCard.addView(divider())
        templateCard.addView(
            bodyText(
                "Skema bebas (https://, appname://). Placeholder diganti otomatis saat dibuka.",
                muted, 12f
            ),
            topParams(8)
        )
        val preview = bodyText("", muted, 12f)
        fun refreshPreview() {
            val sample = inputText.ifBlank { "contoh teks" }
            preview.text = "Pratinjau: " +
                TemplateEngine.fill(templateField.text.toString(), sample)
        }
        templateField.addTextChangedListener(simpleWatcher { refreshPreview() })
        refreshPreview()
        templateCard.addView(preview, topParams(6))
        var selectedTargetPackage: String? = when {
            draftTargetTouched -> draftTargetPackage
            else -> existing?.targetPackage
        }
        templateCard.addView(bodyText("Buka Dengan", fg, 13f).apply {
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        }, topParams(10))
        val targetRow = row()
        lateinit var defaultTargetButton: Button
        lateinit var braveTargetButton: Button
        fun refreshTargetButtons() {
            val braveSelected = selectedTargetPackage == BRAVE_PACKAGE
            defaultTargetButton.background = if (braveSelected) {
                gradientOf(intArrayOf(rgb(61,70,82), rgb(122,134,148)), 999)
            } else {
                gradientOf(intArrayOf(rgb(1,51,123), rgb(46,124,214)), 999)
            }
            braveTargetButton.background = if (braveSelected) {
                gradientOf(intArrayOf(rgb(194,46,5), rgb(232,106,42)), 999)
            } else {
                gradientOf(intArrayOf(rgb(61,70,82), rgb(122,134,148)), 999)
            }
        }
        defaultTargetButton = primaryButton("Default Android") {
            selectedTargetPackage = null
            draftTargetPackage = null
            draftTargetTouched = true
            refreshTargetButtons()
        }.apply { minimumHeight = dp(38); textSize = 13f }
        braveTargetButton = primaryButton("Brave") {
            selectedTargetPackage = BRAVE_PACKAGE
            draftTargetPackage = BRAVE_PACKAGE
            draftTargetTouched = true
            refreshTargetButtons()
        }.apply { minimumHeight = dp(38); textSize = 13f }
        refreshTargetButtons()
        targetRow.addView(defaultTargetButton, weightParams(rightMargin = 8))
        targetRow.addView(braveTargetButton, weightParams())
        templateCard.addView(targetRow, topParams(6))
        content.addView(templateCard, topParams(8))

        // --- Placeholder chips ---
        content.addView(sectionLabel("Placeholder (Ketuk untuk Menyisipkan)"), topParams(10))
        val chipCard = cardLayout(padding = 12)
        val chipGrid = GridLayout(this).apply { columnCount = 2 }
        for ((token, label) in PLACEHOLDER_LABELS) {
            val chip = secondaryButton("$token  $label") {
                val start = templateField.selectionStart.coerceAtLeast(0)
                templateField.text.insert(start, token)
                templateField.requestFocus()
            }.apply {
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                minimumHeight = dp(32)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(6), dp(10), dp(6))
            }
            chipGrid.addView(chip, GridLayout.LayoutParams().apply {
                width = 0
                height = GridLayout.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(3), dp(3), dp(3), dp(3))
            })
        }
        chipCard.addView(chipGrid)
        chipCard.addView(
            bodyText(
                "{encoded} paling aman untuk kata pencarian. {query} mentah bisa " +
                    "merusak URL jika teks mengandung &, ?, #, atau spasi.",
                muted, 12f
            ),
            topParams(8)
        )
        content.addView(chipCard, topParams(8))

        // --- Fallback ---
        content.addView(sectionLabel("Fallback URL (Opsional)"), topParams(10))
        val fallbackCard = cardLayout(padding = 12)
        val fallbackField = plainField("https://... jika aplikasi tujuan tidak ada").apply {
            setText(draftFallback ?: existing?.fallbackUrl ?: "")
        }
        fallbackCard.addView(fallbackField)
        fallbackCard.addView(divider())
        content.addView(fallbackCard, topParams(8))

        val errorLabel = bodyText("", danger, 13f)
        content.addView(errorLabel, topParams(12))

        fun captureDraft() {
            draftName = nameField.text.toString()
            draftIcon = selectedIcon
            draftTemplate = templateField.text.toString()
            draftFallback = fallbackField.text.toString()
            draftTargetPackage = selectedTargetPackage
            draftTargetTouched = true
        }

        content.addView(secondaryButton("Uji Buka") {
            val template = templateField.text.toString().trim()
            val fallback = fallbackField.text.toString().trim()
            val error = TemplateEngine.validateTemplate(template)
                ?: TemplateEngine.validateFallback(fallback)
            if (error != null) {
                errorLabel.text = error
            } else {
                errorLabel.text = ""
                captureDraft()
                val sample = inputText.ifBlank { "contoh teks" }
                val url = TemplateEngine.fill(template, sample)
                openUrl(url, fallback.ifBlank { null }, actionId = -1L, returnTo = SCREEN_EDIT, targetPackage = selectedTargetPackage)
            }
        }, topParams(4))

        val saveRow = row()
        saveRow.addView(secondaryButton("Batal") {
            clearDraft()
            screen = SCREEN_SETTINGS
            render()
        }, weightParams(rightMargin = 10))
        saveRow.addView(primaryButton("Simpan") {
            val name = nameField.text.toString().trim()
            val template = templateField.text.toString().trim()
            val fallback = fallbackField.text.toString().trim()
            val error = when {
                name.isEmpty() -> "Nama aksi tidak boleh kosong."
                else -> TemplateEngine.validateTemplate(template)
                    ?: TemplateEngine.validateFallback(fallback)
            }
            if (error != null) {
                errorLabel.text = error
                return@primaryButton
            }
            if (existing == null) {
                store.insert(name, selectedIcon, template, fallback.ifBlank { null }, targetPackage = selectedTargetPackage)
            } else {
                store.update(
                    existing.id, name, selectedIcon, template,
                    fallback.ifBlank { null },
                    trustedScheme = existing.trustedScheme &&
                        TemplateEngine.schemeOf(existing.template) ==
                        TemplateEngine.schemeOf(template),
                    targetPackage = selectedTargetPackage
                )
            }
            clearDraft()
            toast("Aksi \"$name\" disimpan.")
            screen = SCREEN_SETTINGS
            render()
        }, weightParams())
        content.addView(saveRow, topParams(10))

        if (existing != null && existing.defaultKey == null) {
            content.addView(dangerButton("Hapus Aksi") {
                store.delete(existing.id)
                clearDraft()
                toast("Aksi \"${existing.name}\" dihapus.")
                screen = SCREEN_SETTINGS
                render()
            }, topParams(10))
        }

        root.addView(scrollOf(content), fillParams())
        setContentView(root)
    }

    private fun clearDraft() {
        draftName = null
        draftIcon = null
        draftTemplate = null
        draftFallback = null
        draftTargetPackage = null
        draftTargetTouched = false
    }

    // ================= Membuka tujuan =================

    private fun effectiveText(): String =
        if (translatedText.isNotBlank()) translatedText else inputText

    private fun openAction(action: CustomAction, returnScreen: Int) {
        val url = TemplateEngine.fill(action.template, effectiveText())
        openUrl(url, action.fallbackUrl, actionId = action.id, returnTo = returnScreen, targetPackage = action.targetPackage)
    }

    private fun openUrl(url: String, fallback: String?, actionId: Long, returnTo: Int, targetPackage: String? = null) {
        val scheme = TemplateEngine.schemeOf(url)
        if (TemplateEngine.isBlockedScheme(scheme)) {
            showErrorScreen(
                "Skema \"$scheme\" diblokir demi keamanan.", url, returnTo
            )
            return
        }
        val action = if (actionId >= 0) {
            store.list().firstOrNull { it.id == actionId }
        } else {
            null
        }
        if (TemplateEngine.needsConfirmation(scheme) && action?.trustedScheme != true) {
            pendingUrl = url
            pendingFallback = fallback
            pendingTargetPackage = targetPackage
            pendingActionId = actionId
            pendingReturn = returnTo
            screen = SCREEN_CONFIRM
            render()
        } else {
            launch(url, fallback, returnTo, targetPackage)
        }
    }

    private fun showConfirm() {
        screen = SCREEN_CONFIRM
        val root = screenRoot(backgroundColor = if (shareMode) scrim else null)
        val scheme = TemplateEngine.schemeOf(pendingUrl)
        val cardView = cardLayout(padding = 16, solid = true).apply {
            elevation = 0f
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(
                    view: View, outline: android.graphics.Outline
                ) {
                    outline.setRoundRect(
                        0, 0, view.width, view.height, dp(20).toFloat()
                    )
                }
            }
        }
        cardView.addView(titleText("Buka Deep Link?", 19f))
        cardView.addView(
            bodyText("Aksi ini akan membuka $scheme:// . Lanjut?", fg, 14f),
            topParams(8)
        )
        cardView.addView(bodyText(pendingUrl, muted, 12f), topParams(6))
        val check = CheckBox(this).apply {
            text = "Jangan tanya lagi untuk aksi ini"
            setTextColor(fg)
            textSize = 14f
            visibility = if (pendingActionId >= 0) View.VISIBLE else View.GONE
        }
        cardView.addView(check, topParams(12))
        cardView.addView(primaryButton("Lanjut") {
            if (check.isChecked && pendingActionId >= 0) {
                try {
                    store.setTrusted(pendingActionId, true)
                } catch (t: Throwable) {
                    // Tetap lanjut membuka.
                }
            }
            launch(pendingUrl, pendingFallback, pendingReturn, pendingTargetPackage)
        }, topParams(14))
        cardView.addView(secondaryButton("Batal") {
            screen = pendingReturn; render()
        }, topParams(10))
        addCenteredCard(root, cardView)
        setContentView(root)
    }

    private fun launch(
        url: String,
        fallback: String?,
        returnTo: Int,
        targetPackage: String? = null
    ) {
        if (opening) return
        opening = true
        if (tryOpen(url, targetPackage)) {
            finishLaunch(returnTo)
            return
        }
        opening = false
        launchFallback(url, fallback, returnTo, targetPackage)
    }

    /**
     * Buka URL lewat ACTION_VIEW. Untuk http/https dengan target Brave,
     * package dikunci ke Brave agar tidak lewat Google Search/perantara.
     * Jika Brave tidak ada atau gagal, URL yang sama dicoba lewat
     * browser/aplikasi default Android.
     */
    private fun tryOpen(url: String, targetPackage: String?): Boolean {
        val scheme = TemplateEngine.schemeOf(url)
        val web = scheme == "http" || scheme == "https"
        if (web && targetPackage == BRAVE_PACKAGE) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    setPackage(BRAVE_PACKAGE)
                    addCategory(Intent.CATEGORY_BROWSABLE)
                })
                return true
            } catch (t: Throwable) {
                // Brave tidak terpasang/nonaktif: lanjut ke default Android.
            }
        }
        return try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            true
        } catch (t: Throwable) {
            false
        }
    }

    private fun finishLaunch(returnTo: Int) {
        opening = false
        if (shareMode && returnTo != SCREEN_EDIT) {
            // Selesai melempar: tutup, kembali ke aplikasi asal.
            finish()
            return
        }
        screen = if (returnTo == SCREEN_EDIT) SCREEN_EDIT else SCREEN_DASHBOARD
        render()
    }

    private fun launchFallback(
        originalUrl: String,
        fallback: String?,
        returnTo: Int,
        targetPackage: String? = null
    ) {
        if (fallback.isNullOrBlank()) {
            showErrorScreen(
                "Tidak ada aplikasi yang bisa membuka tujuan ini.",
                originalUrl, returnTo
            )
            return
        }
        if (tryOpen(fallback, targetPackage)) {
            finishLaunch(returnTo)
        } else {
            showErrorScreen(
                "Tujuan utama dan fallback sama-sama gagal dibuka.",
                originalUrl, returnTo
            )
        }
    }

    private fun showErrorScreen(message: String, url: String, returnTo: Int) {
        errorMessage = message
        errorUrl = url
        errorReturn = returnTo
        screen = SCREEN_ERROR
        render()
    }

    private fun showError() {
        screen = SCREEN_ERROR
        val root = screenRoot(backgroundColor = if (shareMode) scrim else null)
        val cardView = cardLayout(padding = 16, solid = true).apply {
            elevation = 0f
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(
                    view: View, outline: android.graphics.Outline
                ) {
                    outline.setRoundRect(
                        0, 0, view.width, view.height, dp(20).toFloat()
                    )
                }
            }
        }
        cardView.addView(titleText("Gagal Membuka", 19f))
        cardView.addView(bodyText(errorMessage, fg, 14f), topParams(8))
        cardView.addView(bodyText(errorUrl, muted, 12f), topParams(6))
        cardView.addView(primaryButton("Salin URL") {
            copyToClipboard(errorUrl)
            toast("URL disalin.")
        }, topParams(14))
        cardView.addView(secondaryButton("Kembali") {
            screen = errorReturn; render()
        }, topParams(10))
        addCenteredCard(root, cardView)
        setContentView(root)
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Lempar Teks", text))
    }

    // ================= Helper UI =================

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(fill: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
        }

    /** Gradasi kiri ke kanan, gelap di kiri terang di kanan. */
    private fun gradientOf(colors: IntArray, radiusDp: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun shade(color: Int, factor: Float): Int = Color.rgb(
        (Color.red(color) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) * factor).toInt().coerceIn(0, 255)
    )

    private fun lighten(color: Int, amount: Float): Int = Color.rgb(
        (Color.red(color) + (255 - Color.red(color)) * amount).toInt(),
        (Color.green(color) + (255 - Color.green(color)) * amount).toInt(),
        (Color.blue(color) + (255 - Color.blue(color)) * amount).toInt()
    )

    /** Warna tile mengikuti aplikasi yang dipilih. */
    private fun tileColors(action: CustomAction): IntArray {
        val key = ((action.packageName ?: "") + " " + action.name + " " +
            action.template).lowercase()
        fun pair(dark: Int, light: Int) = intArrayOf(dark, light)
        return when {
            "instagram" in key -> intArrayOf(
                rgb(46, 49, 146), rgb(123, 31, 162), rgb(214, 41, 118),
                rgb(232, 106, 42)
            )
            "brave" in key -> pair(rgb(194, 46, 5), rgb(232, 106, 42))
            "youtube music" in key || "music.youtube" in key ->
                pair(rgb(74, 0, 0), rgb(139, 0, 0))
            "youtube" in key || "youtu.be" in key ->
                pair(rgb(158, 0, 0), rgb(214, 58, 58))
            "google" in key -> pair(rgb(15, 63, 168), rgb(66, 133, 244))
            "whatsapp" in key -> pair(rgb(7, 94, 64), rgb(37, 211, 102))
            "telegram" in key -> pair(rgb(0, 105, 160), rgb(64, 184, 237))
            "shopee" in key -> pair(rgb(194, 65, 0), rgb(255, 140, 66))
            "tokopedia" in key -> pair(rgb(0, 128, 55), rgb(66, 199, 120))
            "lazada" in key -> pair(rgb(10, 20, 120), rgb(70, 90, 220))
            "tiktok" in key -> pair(rgb(10, 10, 14), rgb(90, 90, 105))
            "facebook" in key -> pair(rgb(10, 70, 160), rgb(80, 150, 240))
            "spotify" in key -> pair(rgb(10, 90, 45), rgb(30, 215, 96))
            else -> {
                val base = iconDominantColor(action) ?: primary
                pair(shade(base, 0.55f), lighten(base, 0.35f))
            }
        }
    }

    /** Warna dominan ikon Quicklaunch, untuk tile aplikasi apa pun. */
    private fun iconDominantColor(action: CustomAction): Int? {
        val pkg = action.packageName ?: return null
        return try {
            val drawable = packageManager.getApplicationIcon(pkg)
            val size = 24
            val bitmap = android.graphics.Bitmap.createBitmap(
                size, size, android.graphics.Bitmap.Config.ARGB_8888
            )
            val canvas = android.graphics.Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            var r = 0L; var g = 0L; var b = 0L; var count = 0L
            for (x in 0 until size) for (y in 0 until size) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) < 200) continue
                val max = maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                val min = minOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                if (max - min < 40) continue
                r += Color.red(pixel); g += Color.green(pixel); b += Color.blue(pixel)
                count++
            }
            if (count == 0L) null
            else Color.rgb((r / count).toInt(), (g / count).toInt(), (b / count).toInt())
        } catch (t: Throwable) {
            null
        }
    }

    /** Aksen gradasi lembut biru ke cyan. */
    private fun gradient(radiusDp: Int): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(primary, accentCyan)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
        }

    /** Latar transparan dengan bingkai tipis, menyatu dengan latar halaman. */
    private fun outlined(radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.TRANSPARENT)
            setStroke(dp(1), borderColor)
        }

    /** Header halaman dengan aksen gradasi lembut. */
    /** Latar header gelombang biru ikon app dengan lingkaran dekorasi. */
    private inner class WaveDrawable : android.graphics.drawable.Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        override fun draw(canvas: android.graphics.Canvas) {
            val b = bounds
            paint.shader = android.graphics.LinearGradient(
                0f, b.top.toFloat(), 0f, b.bottom.toFloat(),
                intArrayOf(rgb(1, 42, 102), primary, accentCyan), null,
                android.graphics.Shader.TileMode.CLAMP
            )
            val path = android.graphics.Path()
            path.moveTo(b.left.toFloat(), b.top.toFloat())
            path.lineTo(b.right.toFloat(), b.top.toFloat())
            path.lineTo(b.right.toFloat(), b.bottom.toFloat())
            path.lineTo(b.left + dp(40).toFloat(), b.bottom.toFloat())
            path.quadTo(
                b.left.toFloat(), b.bottom.toFloat(),
                b.left.toFloat(), b.bottom - dp(40).toFloat()
            )
            path.close()
            canvas.drawPath(path, paint)
            paint.shader = null
            paint.color = Color.argb(30, 255, 255, 255)
            canvas.drawCircle(
                b.right - dp(30).toFloat(), b.bottom - dp(6).toFloat(),
                dp(79).toFloat(), paint
            )
            paint.color = Color.argb(20, 255, 255, 255)
            canvas.drawCircle(
                b.right - dp(96).toFloat(), b.top + dp(2).toFloat(),
                dp(55).toFloat(), paint
            )
        }
        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
            paint.colorFilter = colorFilter
        }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    /** Header besar biru ikon app dengan lingkaran dekorasi dan tombol tonal. */
    private fun bigHeader(
        title: String, subtitle: String, iconRes: Int?, iconDescription: String,
        onIcon: (() -> Unit)? = null, iconFirst: Boolean = false,
        mono: Boolean = false
    ): View = FrameLayout(this).apply {
        background = WaveDrawable()
        fun circle(sizeDp: Int, alpha: Int, gravity: Int, right: Int, top: Int, bottom: Int) {
            addView(View(this@MainActivity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(alpha, 255, 255, 255))
                }
            }, FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply {
                this.gravity = gravity; rightMargin = dp(right)
                topMargin = dp(top); bottomMargin = dp(bottom)
            })
        }
        val rowView = row().apply { setPadding(dp(20), dp(52), dp(20), dp(46)) }
        val texts = column()
        texts.addView(TextView(this@MainActivity).apply {
            text = title; textSize = 22f; setTextColor(Color.WHITE)
            setTypeface(
                if (mono) Typeface.MONOSPACE else Typeface.DEFAULT, Typeface.BOLD
            )
        })
        if (subtitle.isNotBlank()) {
            texts.addView(bodyText(subtitle, Color.argb(225, 255, 255, 255), 12f).apply {
                if (mono) setTypeface(Typeface.MONOSPACE, Typeface.NORMAL)
            }, topParams(3))
        }
        val iconView = if (iconRes != null && onIcon != null) {
            ImageButton(this@MainActivity).apply {
                setImageResource(iconRes); setColorFilter(rgb(1, 51, 123))
                contentDescription = iconDescription
                background = rounded(Color.WHITE, 14)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(10), dp(10), dp(10), dp(10))
                setOnClickListener {
                    try { onIcon() } catch (t: Throwable) {
                        toast("Terjadi kesalahan: ${t.javaClass.simpleName}: ${t.message}")
                    }
                }
            }
        } else null
        if (iconFirst && iconView != null) {
            rowView.addView(iconView, fixedParams(42, 42))
            rowView.addView(texts, weightParams(leftMargin = 12))
        } else {
            rowView.addView(texts, weightParams())
            if (iconView != null) rowView.addView(
                iconView, fixedParams(42, 42).apply { leftMargin = dp(10) })
        }
        addView(rowView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun gradientHeader(
        title: String, subtitle: String, compact: Boolean = false, gray: Boolean = false
    ): View =
        column().apply {
            background = if (gray) gradientOf(
                intArrayOf(rgb(23, 29, 36), rgb(61, 70, 82)), 18
            ) else gradient(18)
            setPadding(dp(18), dp(if (compact) 9 else 16), dp(18), dp(if (compact) 9 else 16))
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = if (compact) 16f else 24f
                setTextColor(Color.WHITE)
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            })
            if (subtitle.isNotBlank()) {
                addView(bodyText(subtitle, rgb(220, 239, 255), 13f), topParams(3))
            }
        }

    /** Root dengan padding aman dari status bar / navigation bar / keyboard. */
    private fun screenRoot(
        backgroundColor: Int? = null, fullBleed: Boolean = false
    ): LinearLayout =
        LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(backgroundColor ?: bg)
        if (backgroundColor == null) {
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(bg)
            )
            window.clearFlags(
                android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND
            )
        } else {
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            )
        }
        if (fullBleed) setPadding(0, 0, 0, dp(12))
        else setPadding(dp(16), dp(12), dp(16), dp(12))
        setOnApplyWindowInsetsListener { view, insets ->
            val left: Int
            val top: Int
            val right: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                left = bars.left; top = bars.top; right = bars.right
                bottom = maxOf(bars.bottom, ime.bottom)
            } else {
                @Suppress("DEPRECATION") left = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION") top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION") right = insets.systemWindowInsetRight
                @Suppress("DEPRECATION") bottom = insets.systemWindowInsetBottom
            }
            if (fullBleed) {
                view.setPadding(0, 0, 0, dp(12) + bottom)
            } else {
                view.setPadding(dp(16) + left, dp(12) + top, dp(16) + right, dp(12) + bottom)
            }
            insets
        }
    }

    private fun column(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
    }

    private fun row(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun scrollOf(content: View): ScrollView = ScrollView(this).apply {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        addView(content)
    }

    /** Kartu melayang pas di tengah layar, dengan margin samping ekstra. */
    private fun addCenteredCard(
        root: LinearLayout,
        cardView: View,
        onOutsideTap: (() -> Unit)? = null
    ) {
        val content = column().apply {
            setPadding(dp(10), dp(12), dp(10), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }
        fun spacer(): View = View(this).apply {
            if (onOutsideTap != null) {
                isClickable = true
                setOnClickListener {
                    try {
                        onOutsideTap()
                    } catch (t: Throwable) {
                        toast("Terjadi kesalahan: ${t.javaClass.simpleName}: ${t.message}")
                    }
                }
            }
        }
        content.addView(spacer(), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        cardView.isClickable = true
        content.addView(cardView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        content.addView(spacer(), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(scrollOf(content), fillParams())
    }

    /** Latar solid dengan bingkai halus; tidak transparan. */
    private fun solidCard(radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(card)
            setStroke(dp(1), borderColor)
        }

    private fun cardLayout(padding: Int = 16, solid: Boolean = false): LinearLayout =
        column().apply {
            background = solidCard(20)
            elevation = if (solid) dp(1).toFloat() else 0f
            setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
        }

    private fun titleText(text: String, size: Float): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(fg)
        setTypeface(Typeface.DEFAULT, Typeface.BOLD)
    }

    private fun bodyText(text: String, color: Int, size: Float): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
        }

    private fun sectionLabel(text: String): TextView =
        bodyText(text, fg, 15f).apply {
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(dividerColor)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        )
    }

    private fun baseButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = dp(48)
            setOnClickListener {
                try {
                    onClick()
                } catch (t: Throwable) {
                    toast("Terjadi kesalahan: ${t.javaClass.simpleName}: ${t.message}")
                }
            }
        }

    private fun primaryButton(label: String, onClick: () -> Unit): Button =
        baseButton(label, onClick).apply {
            minimumHeight = dp(52)
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            background = gradientOf(
                intArrayOf(rgb(1, 51, 123), rgb(46, 124, 214)), 16
            )
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }

    private fun secondaryButton(label: String, onClick: () -> Unit): Button =
        baseButton(label, onClick).apply {
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            background = gradientOf(intArrayOf(rgb(61,70,82), rgb(122,134,148)), 16)
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }

    /** Tombol hapus: aksen background merah muda, teks merah. */
    private fun dangerButton(label: String, onClick: () -> Unit): Button =
        baseButton(label, onClick).apply {
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            background = gradientOf(intArrayOf(rgb(105,0,0), rgb(170,20,20)), 16)
            setPadding(dp(16), dp(10), dp(16), dp(10))
        }

    private fun textButton(label: String, onClick: () -> Unit): Button =
        baseButton(label, onClick).apply {
            setTextColor(primary)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            background = rounded(Color.TRANSPARENT, 12)
            minimumHeight = dp(44)
            setPadding(dp(14), dp(8), dp(6), dp(8))
        }

    /** Tombol ikon vektor (pensil/chevron) dengan warna mengikuti tema. */
    private fun drawableIconButton(resId: Int, description: String, onClick: () -> Unit):
        ImageButton = ImageButton(this).apply {
            setImageResource(resId)
            setColorFilter(fg)
            contentDescription = description
            background = rounded(tile, 16)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(9), dp(9), dp(9), dp(9))
            setOnClickListener {
                try {
                    onClick()
                } catch (t: Throwable) {
                    toast("Terjadi kesalahan: ${t.javaClass.simpleName}: ${t.message}")
                }
            }
        }

    /** Navigasi bawah 2 halaman: Dashboard dan Pengaturan. */
    private fun bottomNav(selected: Int): View {
        val nav = column().apply {
            background = outlined(20)
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val tabs = row()
        fun tab(label: String, iconRes: Int, target: Int): View {
            val isSelected = selected == target
            val color = if (isSelected) primary else muted
            val tabView = column().apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(4))
                isClickable = true
                setOnClickListener {
                    try {
                        if (!isSelected) {
                            screen = target
                            render()
                        }
                    } catch (t: Throwable) {
                        toast("Terjadi kesalahan: ${t.javaClass.simpleName}: ${t.message}")
                    }
                }
            }
            tabView.addView(ImageView(this).apply {
                setImageResource(iconRes)
                setColorFilter(color)
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
            })
            tabView.addView(bodyText(label, color, 12f).apply {
                gravity = Gravity.CENTER
                if (isSelected) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            })
            return tabView
        }
        tabs.addView(tab("Dashboard", R.drawable.ic_home, SCREEN_DASHBOARD), weightParams())
        tabs.addView(tab("Pengaturan", R.drawable.ic_settings, SCREEN_SETTINGS), weightParams())
        nav.addView(tabs)
        return nav
    }

    private fun iconButton(label: String, fill: Int, onClick: () -> Unit): Button =
        baseButton(label, onClick).apply {
            textSize = 18f
            setTextColor(fg)
            background = rounded(fill, 12)
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
        }

    /** Tile ikon membulat berisi emoji / inisial aksi. */
    private fun iconTile(icon: String, sizeDp: Int, fill: Int? = null): TextView =
        TextView(this).apply {
        text = if (icon.startsWith("\u25B6")) "" else icon
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(if (icon.startsWith("\u25B6")) Color.WHITE else fg)
        background = if (icon.startsWith("\u25B6")) {
            android.graphics.drawable.LayerDrawable(arrayOf(
                resources.getDrawable(R.drawable.ic_youtube, theme)
            )).apply { setLayerInset(0, dp(5), dp(9), dp(5), dp(9)) }
        } else {
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.TRANSPARENT)
            }
        }
        textSize = if (icon.length <= 2 && icon.all { it.isLetterOrDigit() }) sizeDp * 0.44f else sizeDp * 0.78f
        if (icon.length <= 2 && icon.all { it.isLetterOrDigit() }) {
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        }
        minimumWidth = dp(sizeDp)
        minimumHeight = dp(sizeDp)
    }

    private fun iconTileButton(icon: String, sizeDp: Int): Button =
        Button(this).apply {
            text = if (icon.startsWith("\u25B6")) "" else icon
            isAllCaps = false
            textSize = sizeDp * 0.55f
            includeFontPadding = false
            setTextColor(if (icon.startsWith("\u25B6")) Color.WHITE else fg)
            background = if (icon.startsWith("\u25B6")) {
                android.graphics.drawable.LayerDrawable(arrayOf(
                    resources.getDrawable(R.drawable.ic_youtube, theme)
                )).apply { setLayerInset(0, dp(5), dp(9), dp(5), dp(9)) }
            } else {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(Color.TRANSPARENT)
                }
            }
            minWidth = 0
            minimumWidth = dp(sizeDp)
            minHeight = 0
            minimumHeight = dp(sizeDp)
            setPadding(0, 0, 0, 0)
        }

    private fun plainField(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        setHintTextColor(muted)
        setTextColor(fg)
        textSize = 14f
        isSingleLine = true
        setBackgroundColor(Color.TRANSPARENT)
        setPadding(0, dp(6), 0, dp(6))
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    }

    private fun weightParams(leftMargin: Int = 0, rightMargin: Int = 0):
        LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            this.leftMargin = dp(leftMargin)
            this.rightMargin = dp(rightMargin)
        }

    private fun fixedParams(widthDp: Int, heightDp: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(dp(widthDp), dp(heightDp))

    /** Header menembus padding root sampai tepi layar dan bar notifikasi. */
    private fun fullBleedParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            leftMargin = -dp(16); rightMargin = -dp(16); topMargin = 0
        }

    private fun topParams(topDp: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(topDp) }

    private fun fillParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.MATCH_PARENT
        )

    private fun simpleWatcher(onChange: (String) -> Unit): TextWatcher =
        object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                onChange(s?.toString() ?: "")
            }
        }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val BRAVE_PACKAGE = "com.brave.browser"
        private var cachedApps: List<Pair<String, String>>? = null
        private const val SCREEN_DASHBOARD = 0
        private const val SCREEN_SETTINGS = 1
        private const val SCREEN_EDIT = 2
        private const val SCREEN_PICKER = 3
        private const val SCREEN_CONFIRM = 4
        private const val SCREEN_ERROR = 5
        private const val SCREEN_SHARE_INPUT = 6
        private const val SCREEN_PICK_APP = 7
        private const val ACTION_SHORTCUT_CARD = "com.lemparteks.app.SHORTCUT_CARD"

        private const val KEY_TEXT = "input_text"
        private const val KEY_SCREEN = "screen"
        private const val KEY_EDITING = "editing_id"
        private const val KEY_SHARE_MODE = "share_mode"
        private const val KEY_PROCESS_TEXT = "process_text_mode"
        private const val KEY_SHORTCUT = "shortcut_mode"
        private const val KEY_SHARED_ORIGINAL = "shared_original"
        private const val KEY_SHARED_TITLE = "shared_title"
        private const val PREFS = "lemparteks_prefs"
        private const val KEY_CRASH = "crash_log"

        private val EMOJI_CHOICES = listOf(
            "\uD83D\uDE80", "\uD83C\uDF10", "\uD83D\uDD0E", "\uD83D\uDED2", "\u25B6\uFE0F",
            "\uD83C\uDFAC", "\uD83D\uDCB0", "\uD83C\uDFB5", "\uD83D\uDCAC",
            "\uD83D\uDDFA\uFE0F", "\uD83D\uDCDA", "\u2B50", "\uD83E\uDD16",
            "\uD83D\uDCF7", "\uD83D\uDCF1", "\uD83C\uDFAE", "\u2764\uFE0F",
            "\uD83D\uDCF0", "\uD83C\uDF54", "\u2708\uFE0F", "\uD83D\uDCCD"
        )

        private val PLACEHOLDER_LABELS = listOf(
            "{encoded}" to "Teks ter-encode",
            "{query}" to "Kueri lengkap",
            "{slug}" to "Slug URL",
            "{lowercase}" to "Huruf kecil",
            "{uppercase}" to "Huruf besar",
            "{firstword}" to "Kata pertama"
        )
    }
}
