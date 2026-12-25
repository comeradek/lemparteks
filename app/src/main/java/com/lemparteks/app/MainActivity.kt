package com.lemparteks.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Lempar Teks: dua halaman saja, Dashboard dan Pengaturan (gear).
 * UI dibangun programatis dengan Views bawaan framework, gaya Mono Kotak:
 * hitam-putih, monospace, sudut kotak, garis tegas. Tanpa library UI.
 */
class MainActivity : Activity() {

    private lateinit var store: ActionStore
    private var inputText: String = ""
    private var onSettingsPage: Boolean = false
    private var opening: Boolean = false

    private val isNight: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private val bg get() = if (isNight) Color.BLACK else Color.WHITE
    private val fg get() = if (isNight) Color.WHITE else Color.BLACK
    private val muted get() = if (isNight) Color.rgb(170, 170, 170) else Color.rgb(90, 90, 90)
    private val surface get() = if (isNight) Color.rgb(18, 18, 18) else Color.WHITE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ActionStore(this)
        try {
            store.seedIfNeeded()
        } catch (e: Exception) {
            // Dashboard tetap harus terbuka walau seed gagal.
        }
        registerBackCallback()
        inputText = savedInstanceState?.getString(KEY_TEXT)
            ?: intentText(intent)
            ?: ""
        onSettingsPage = savedInstanceState?.getBoolean(KEY_SETTINGS) ?: false
        if (onSettingsPage) showSettings() else showDashboard()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intentText(intent)?.let {
            inputText = it
            showDashboard()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TEXT, inputText)
        outState.putBoolean(KEY_SETTINGS, onSettingsPage)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (onSettingsPage) showDashboard() else super.onBackPressed()
    }

    /**
     * Android 13+ (targetSdk 35) tidak lagi memanggil onBackPressed.
     * Tanpa callback ini, tombol Back di Pengaturan menutup aplikasi
     * alih-alih kembali ke Dashboard.
     */
    private fun registerBackCallback() {
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) {
                if (onSettingsPage) showDashboard() else finish()
            }
        }
    }

    private fun intentText(intent: Intent?): String? = when (intent?.action) {
        Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
        Intent.ACTION_PROCESS_TEXT ->
            intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        else -> null
    }

    // ---------- Halaman 1: Dashboard ----------

    private fun showDashboard() {
        onSettingsPage = false
        val root = verticalRoot()

        val header = horizontalRow()
        header.addView(titleText("Lempar Teks"), weightParams())
        header.addView(squareButton("\u2699") { showSettings() }, fixedParams(40, 40))
        root.addView(header)

        val input = EditText(this).apply {
            setText(inputText)
            setSelection(text.length)
            hint = "Tempel teks di sini..."
            setHintTextColor(muted)
            setTextColor(fg)
            typeface = Typeface.MONOSPACE
            textSize = 16f
            gravity = Gravity.TOP or Gravity.START
            background = border(surface)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        // Tinggi tetap supaya ringkas, tidak memenuhi seluruh layar.
        root.addView(input, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(150)
        ).apply { topMargin = dp(10) })

        val tools = horizontalRow()
        val cleanBtn = plainButton("Bersihkan link") {
            inputText = TemplateEngine.cleanLinks(input.text.toString())
            input.setText(inputText)
            input.setSelection(input.text.length)
        }
        val clearBtn = plainButton("Hapus teks") {
            inputText = ""
            input.setText("")
        }
        tools.addView(cleanBtn, weightParams(rightMargin = 8))
        tools.addView(clearBtn, weightParams())
        root.addView(tools, topParams(8))

        val goBtn = primaryButton("GO \u2192") {
            if (inputText.isNotBlank()) showActionPicker()
        }
        fun refreshGo() {
            val enabled = inputText.isNotBlank()
            goBtn.isEnabled = enabled
            goBtn.alpha = if (enabled) 1f else 0.3f
        }
        input.addTextChangedListener(simpleWatcher {
            inputText = it
            refreshGo()
        })
        refreshGo()
        root.addView(goBtn, topParams(10))
        root.addView(
            bodyText("GO menampilkan pilihan Action untuk teks di atas.", muted, 12f),
            topParams(8)
        )

        setContentView(root)
    }

    // ---------- Dialog Pilih Action ----------

    private fun showActionPicker() {
        val actions = store.list()
        if (actions.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Belum ada Action")
                .setMessage("Tambahkan Custom Action dulu di Pengaturan.")
                .setPositiveButton("Pengaturan") { _, _ -> showSettings() }
                .setNegativeButton("Batal", null)
                .show()
            return
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(4))
        }
        container.addView(bodyText("Untuk teks: ${inputText.trim()}", muted, 13f))

        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        lateinit var dialog: AlertDialog
        fun rebuild(filter: String) {
            listContainer.removeAllViews()
            val shown = actions.filter {
                filter.isBlank() || it.name.contains(filter, ignoreCase = true)
            }
            if (shown.isEmpty()) {
                listContainer.addView(bodyText("Tidak ada Action yang cocok.", muted, 14f))
            }
            for (action in shown) {
                val preview = TemplateEngine.fill(action.template, inputText)
                val row = Button(this).apply {
                    text = "${action.icon}  ${action.name}\n$preview"
                    isAllCaps = false
                    typeface = Typeface.MONOSPACE
                    textSize = 13f
                    setTextColor(fg)
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    background = border(surface)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    minimumHeight = dp(48)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    setOnClickListener {
                        try {
                            dialog.dismiss()
                            openAction(action)
                        } catch (e: Exception) {
                            toast("Gagal membuka: ${e.message}")
                        }
                    }
                }
                listContainer.addView(row, topParams(6))
            }
        }

        if (actions.size > 8) {
            val search = field("Cari Action...")
            search.addTextChangedListener(simpleWatcher { rebuild(it) })
            container.addView(search, topParams(10))
        }
        container.addView(listContainer)
        rebuild("")

        dialog = AlertDialog.Builder(this)
            .setTitle("Kirim ke mana?")
            .setView(ScrollView(this).apply { addView(container) })
            .setNegativeButton("Batal", null)
            .create()
        dialog.show()
    }

    // ---------- Membuka tujuan ----------

    private fun openAction(action: CustomAction) {
        if (opening) return
        val url = TemplateEngine.fill(action.template, inputText)
        val scheme = TemplateEngine.schemeOf(url)
        if (TemplateEngine.isBlockedScheme(scheme)) {
            showOpenError(url, "Skema \"$scheme\" diblokir demi keamanan.")
            return
        }
        if (TemplateEngine.needsConfirmation(scheme) && !action.trustedScheme) {
            confirmScheme(scheme) { dontAskAgain ->
                if (dontAskAgain) store.setTrusted(action.id, true)
                launch(url, action.fallbackUrl)
            }
        } else {
            launch(url, action.fallbackUrl)
        }
    }

    private fun confirmScheme(scheme: String?, onConfirm: (Boolean) -> Unit) {
        val check = CheckBox(this).apply {
            text = "Jangan tanya lagi untuk Action ini"
            typeface = Typeface.MONOSPACE
            setTextColor(fg)
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
            addView(bodyText("Action ini akan membuka $scheme:// . Lanjut?", fg, 15f))
            addView(check, topParams(10))
        }
        AlertDialog.Builder(this)
            .setTitle("Buka deep link?")
            .setView(container)
            .setPositiveButton("Lanjut") { _, _ -> onConfirm(check.isChecked) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun launch(url: String, fallbackUrl: String?) {
        if (opening) return
        opening = true
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            opening = false
        } catch (e: Exception) {
            // ActivityNotFound, Security, Uri rusak, dll: jangan force close.
            opening = false
            launchFallback(url, fallbackUrl)
        }
    }

    private fun launchFallback(originalUrl: String, fallbackUrl: String?) {
        if (fallbackUrl.isNullOrBlank()) {
            showOpenError(originalUrl, "Tidak ada aplikasi yang bisa membuka tujuan ini.")
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)))
        } catch (e: Exception) {
            showOpenError(originalUrl, "Tujuan utama dan fallback sama-sama gagal dibuka.")
        }
    }

    private fun showOpenError(url: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle("Gagal membuka")
            .setMessage("$message\n\n$url")
            .setPositiveButton("Salin URL") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Lempar Teks", url))
                toast("URL disalin.")
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    // ---------- Halaman 2: Pengaturan ----------

    private fun showSettings() {
        onSettingsPage = true
        val root = verticalRoot()

        val header = horizontalRow()
        header.addView(squareButton("\u2190") { showDashboard() }, fixedParams(40, 40))
        val title = titleText("Pengaturan").apply { gravity = Gravity.CENTER }
        header.addView(title, weightParams())
        header.addView(View(this), fixedParams(40, 40))
        root.addView(header)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(10))
        }

        content.addView(sectionLabel("Custom Action"))
        val actions = store.list()
        if (actions.isEmpty()) {
            content.addView(bodyText("Belum ada Action.", muted, 14f))
        }
        actions.forEachIndexed { index, action ->
            val row = horizontalRow()
            row.setPadding(0, dp(6), 0, dp(6))
            row.addView(bodyText(action.icon, fg, 18f), fixedParams(36, 36))
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(bodyText(action.name, fg, 15f))
            texts.addView(bodyText(action.template, muted, 11f).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            row.addView(texts, weightParams(rightMargin = 6))
            row.addView(smallButton("\u2191") {
                store.move(action.id, -1); showSettings()
            }.apply { isEnabled = index > 0; alpha = if (index > 0) 1f else 0.3f })
            row.addView(smallButton("\u2193") {
                store.move(action.id, 1); showSettings()
            }.apply {
                isEnabled = index < actions.lastIndex
                alpha = if (index < actions.lastIndex) 1f else 0.3f
            }, leftParams(6))
            row.addView(smallButton("Edit") { showEditDialog(action) }, leftParams(6))
            content.addView(row)
            content.addView(divider())
        }

        content.addView(plainButton("+ Tambah Action") { showEditDialog(null) }, topParams(10))

        content.addView(sectionLabel("Umum"))
        val restoreRow = horizontalRow()
        val restoreTexts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        restoreTexts.addView(bodyText("Pulihkan Action bawaan", fg, 14f))
        restoreTexts.addView(bodyText("Menambah kembali Google jika terhapus", muted, 11f))
        restoreRow.addView(restoreTexts, weightParams(rightMargin = 6))
        restoreRow.addView(smallButton("Pulihkan") {
            toast(
                if (store.restoreDefault()) "Action Google dipulihkan."
                else "Action Google sudah ada."
            )
            showSettings()
        })
        content.addView(restoreRow)
        content.addView(divider())
        content.addView(bodyText("Tema: mengikuti tema sistem", fg, 14f), topParams(10))
        content.addView(
            bodyText("Tentang: Lempar Teks 1.1, lokal, tanpa akun.", muted, 12f),
            topParams(8)
        )

        root.addView(ScrollView(this).apply { addView(content) },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ))
        setContentView(root)
    }

    // ---------- Dialog Tambah/Edit Action ----------

    private fun showEditDialog(existing: CustomAction?) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(4))
        }

        container.addView(sectionLabel("Nama Action"))
        val nameField = field("Mis. Shopee").apply { setText(existing?.name ?: "") }
        container.addView(nameField)

        container.addView(sectionLabel("Ikon (emoji)"))
        val iconField = field("Satu emoji").apply {
            setText(existing?.icon ?: "\uD83D\uDD0E")
        }
        container.addView(iconField)
        val iconGrid = GridLayout(this).apply { columnCount = 5 }
        for (emoji in listOf(
            "\uD83D\uDD0E", "\uD83D\uDED2", "\u25B6\uFE0F", "\uD83C\uDF10", "\uD83D\uDCAC",
            "\uD83D\uDDFA\uFE0F", "\uD83C\uDFAC", "\uD83C\uDFB5", "\uD83D\uDCDA", "\u2B50"
        )) {
            iconGrid.addView(smallButton(emoji) { iconField.setText(emoji) })
        }
        container.addView(iconGrid, topParams(6))

        container.addView(sectionLabel("Template URL / deep link"))
        val templateField = field("https://contoh.com/search?q={encoded}").apply {
            setText(existing?.template ?: "https://contoh.com/search?q={encoded}")
        }
        container.addView(templateField)

        val chipGrid = GridLayout(this).apply { columnCount = 3 }
        for (placeholder in TemplateEngine.PLACEHOLDERS) {
            val token = "{$placeholder}"
            chipGrid.addView(smallButton(token) {
                val start = templateField.selectionStart.coerceAtLeast(0)
                templateField.text.insert(start, token)
            })
        }
        container.addView(chipGrid, topParams(6))
        container.addView(
            bodyText(
                "{encoded} direkomendasikan untuk kata pencarian. " +
                    "{query} mentah bisa merusak URL jika teks mengandung &, ?, #, atau spasi.",
                muted, 12f
            ), topParams(6)
        )

        container.addView(sectionLabel("Fallback URL (opsional)"))
        val fallbackField = field("https://...").apply {
            setText(existing?.fallbackUrl ?: "")
        }
        container.addView(fallbackField)

        container.addView(sectionLabel("Preview"))
        val preview = bodyText("", fg, 13f).apply {
            background = border(surface)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        fun refreshPreview() {
            val sample = inputText.ifBlank { "contoh teks" }
            preview.text = TemplateEngine.fill(templateField.text.toString(), sample)
        }
        templateField.addTextChangedListener(simpleWatcher { refreshPreview() })
        refreshPreview()
        container.addView(preview)

        container.addView(plainButton("Uji Buka") {
            val template = templateField.text.toString().trim()
            val fallback = fallbackField.text.toString().trim()
            val error = TemplateEngine.validateTemplate(template)
                ?: TemplateEngine.validateFallback(fallback)
            if (error != null) {
                toast(error)
            } else {
                val sample = inputText.ifBlank { "contoh teks" }
                val url = TemplateEngine.fill(template, sample)
                val scheme = TemplateEngine.schemeOf(url)
                if (TemplateEngine.needsConfirmation(scheme)) {
                    confirmScheme(scheme) { launch(url, fallback.ifBlank { null }) }
                } else {
                    launch(url, fallback.ifBlank { null })
                }
            }
        }, topParams(10))

        val builder = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Tambah Action" else "Edit Action")
            .setView(ScrollView(this).apply { addView(container) })
            .setPositiveButton("Simpan", null)
            .setNegativeButton("Batal", null)
        if (existing != null) builder.setNeutralButton("Hapus", null)
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
              try {
                val name = nameField.text.toString().trim()
                val icon = iconField.text.toString().trim().ifBlank { "\uD83D\uDD0E" }
                val template = templateField.text.toString().trim()
                val fallback = fallbackField.text.toString().trim()
                val error = when {
                    name.isEmpty() -> "Nama Action tidak boleh kosong."
                    else -> TemplateEngine.validateTemplate(template)
                        ?: TemplateEngine.validateFallback(fallback)
                }
                if (error != null) {
                    toast(error)
                    return@setOnClickListener
                }
                if (existing == null) {
                    store.insert(name, icon, template, fallback.ifBlank { null })
                } else {
                    val schemeChanged =
                        TemplateEngine.schemeOf(existing.template) !=
                            TemplateEngine.schemeOf(template)
                    store.update(
                        existing.id, name, icon, template,
                        fallback.ifBlank { null },
                        trustedScheme = existing.trustedScheme && !schemeChanged
                    )
                }
                dialog.dismiss()
                showSettings()
              } catch (e: Exception) {
                toast("Gagal menyimpan: ${e.message}")
              }
            }
            if (existing != null) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                    AlertDialog.Builder(this)
                        .setTitle("Hapus Action?")
                        .setMessage("\"${existing.name}\" akan dihapus.")
                        .setPositiveButton("Hapus") { _, _ ->
                            store.delete(existing.id)
                            dialog.dismiss()
                            showSettings()
                        }
                        .setNegativeButton("Batal", null)
                        .show()
                }
            }
        }
        dialog.show()
    }

    // ---------- Helper UI Mono Kotak ----------

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun border(fill: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = 0f
        setColor(fill)
        setStroke(dp(2), fg)
    }

    private fun verticalRoot(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(bg)
        setPadding(dp(14), dp(10), dp(14), dp(10))
        // targetSdk 35 memaksa edge-to-edge: tanpa insets, header tertutup
        // status bar dan tombol GO tertutup navigation bar (screenshot user).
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
                @Suppress("DEPRECATION")
                left = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                right = insets.systemWindowInsetRight
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            view.setPadding(dp(14) + left, dp(10) + top, dp(14) + right, dp(10) + bottom)
            insets
        }
    }

    private fun horizontalRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun titleText(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 18f
        setTextColor(fg)
        setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
    }

    private fun bodyText(text: String, color: Int, size: Float): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            typeface = Typeface.MONOSPACE
        }

    private fun sectionLabel(text: String): TextView =
        bodyText(text.uppercase(), muted, 12f).apply {
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(0, dp(12), 0, dp(4))
        }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(if (isNight) Color.rgb(60, 60, 60) else Color.rgb(210, 210, 210))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        )
    }

    private fun baseButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            typeface = Typeface.MONOSPACE
            textSize = 14f
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = dp(40)
            setOnClickListener {
                try {
                    onClick()
                } catch (e: Exception) {
                    // Error apa pun jadi pesan, bukan force close.
                    toast("Terjadi kesalahan: ${e.message}")
                }
            }
        }

    private fun plainButton(label: String, onClick: () -> Unit): Button =
        baseButton(label, onClick).apply {
            setTextColor(fg)
            background = border(surface)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }

    private fun primaryButton(label: String, onClick: () -> Unit): Button =
        baseButton(label, onClick).apply {
            textSize = 17f
            minimumHeight = dp(52)
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(bg)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 0f
                setColor(fg)
            }
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

    private fun squareButton(label: String, onClick: () -> Unit): Button =
        baseButton(label, onClick).apply {
            textSize = 18f
            setTextColor(fg)
            background = border(surface)
            setPadding(0, 0, 0, 0)
        }

    private fun smallButton(label: String, onClick: () -> Unit): Button =
        baseButton(label, onClick).apply {
            textSize = 13f
            setTextColor(fg)
            background = border(surface)
            minimumHeight = dp(36)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }

    private fun field(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        setHintTextColor(muted)
        setTextColor(fg)
        typeface = Typeface.MONOSPACE
        textSize = 14f
        isSingleLine = true
        minimumHeight = dp(44)
        background = border(surface)
        setPadding(dp(10), dp(8), dp(10), dp(8))
    }

    private fun weightParams(rightMargin: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            this.rightMargin = dp(rightMargin)
        }

    private fun fixedParams(widthDp: Int, heightDp: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(dp(widthDp), dp(heightDp))

    private fun topParams(topDp: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(topDp) }

    private fun leftParams(leftDp: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { leftMargin = dp(leftDp) }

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
        private const val KEY_TEXT = "input_text"
        private const val KEY_SETTINGS = "on_settings"
    }
}
