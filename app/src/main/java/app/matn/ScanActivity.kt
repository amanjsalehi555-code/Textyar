package app.matn

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.util.Patterns
import android.view.*
import android.widget.*
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.concurrent.thread

class ScanActivity : Activity() {

    private lateinit var pickView: PickView
    private lateinit var resultEdit: EditText
    private lateinit var resultPanel: LinearLayout
    private lateinit var emptyHint: TextView
    private val chips = mutableListOf<TextView>()
    private var tts: TtsHelper? = null
    private var currentMode = 1

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        tts = TtsHelper(this)
        currentMode = Ocr.mode(this)

        val isScreen = intent.getBooleanExtra("screen", false)
        val bmp = if (isScreen) {
            CaptureService.shot ?: run { toast("تصویر صفحه نیست"); finish(); return }
        } else {
            val uri = intent.data ?: intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                ?: run { toast("عکسی نیست"); finish(); return }
            try {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, info, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val max = maxOf(info.size.width, info.size.height)
                    if (max > 2500) d.setTargetSize(info.size.width * 2500 / max, info.size.height * 2500 / max)
                }.copy(Bitmap.Config.ARGB_8888, false)
            } catch (_: Exception) {
                toast("عکس باز نشد"); finish(); return
            }
        }

        pickView = PickView(this, bmp)

        val top = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(8))
            setBackgroundColor(Color.parseColor("#0B1220"))
        }
        listOf("English", "فارسی/کوردی", "عربی", "ترکی").forEachIndexed { i, name ->
            val chip = TextView(this).apply {
                text = name
                setTextColor(Color.WHITE)
                textSize = 13f
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener {
                    if (!pickView.busy) {
                        Ocr.setMode(this@ScanActivity, i)
                        currentMode = i
                        updateChips()
                        runOcr(bmp, pickView.area)
                    }
                }
                press()
            }
            chips.add(chip)
            top.addView(chip, LinearLayout.LayoutParams(-2, -2).apply {
                setMargins(dp(4), 0, dp(4), 0)
            })
        }

        resultEdit = EditText(this).apply {
            hint = "متن استخراج‌شده…"
            maxLines = 6
            minLines = 3
            setTextColor(Color.WHITE)
            setHintTextColor(MUTED)
            textSize = 15f
            background = round(14, Color.parseColor("#1E293B"))
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setTextIsSelectable(true)
        }

        emptyHint = TextView(this).apply {
            text = "متنی پیدا نشد\nناحیه را بزرگ‌تر کنید یا زبان را عوض کنید"
            setTextColor(MUTED)
            gravity = Gravity.CENTER
            textSize = 13.5f
            setPadding(0, dp(14), 0, dp(6))
            visibility = View.GONE
        }

        resultPanel = column(14).apply {
            background = round(22, Color.parseColor("#0F172A"))
            visibility = View.GONE
            elevation = dp(10).toFloat()
        }
        resultPanel.addView(resultEdit)
        resultPanel.addView(emptyHint)

        val primary = LinearLayout(this)
        fun pBtn(label: String, color: Int, action: () -> Unit) {
            val b = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 13.5f
                setPadding(0, dp(13), 0, dp(13))
                background = round(13, color)
                setOnClickListener { action() }
                press()
            }
            primary.addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            })
        }
        pBtn("📋 کپی", BLUE) { copy(resultEdit.text.toString()) }
        pBtn("🔊 خواندن", Color.parseColor("#0EA5E9")) {
            tts?.speak(resultEdit.text.toString(), currentMode)
        }
        pBtn("📤 اشتراک", Color.parseColor("#8B5CF6")) {
            val t = resultEdit.text.toString()
            if (t.isBlank()) { toast("متنی نیست"); return@pBtn }
            startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t),
                "اشتراک"
            ))
        }
        resultPanel.addView(primary, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        val secondary = LinearLayout(this).apply { setPadding(0, dp(4), 0, 0) }
        fun sBtn(label: String, action: () -> Unit) {
            val b = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(SKY)
                textSize = 12.8f
                setPadding(0, dp(11), 0, dp(9))
                setOnClickListener { action() }
                press(0.94f)
            }
            secondary.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
        }
        sBtn("🔗 هوشمند") { smart() }
        sBtn("💾 ذخیره") {
            val t = resultEdit.text.toString()
            if (t.isBlank()) { toast("متنی نیست"); return@sBtn }
            Store.add(this, "notes", t.lineSequence().firstOrNull()?.take(40) ?: "بدون عنوان", t)
            toast("ذخیره شد"); vibrate()
        }
        sBtn("📄 TXT") { saveTxt() }
        sBtn("🌐 ترجمه") {
            val t = resultEdit.text.toString()
            if (t.isBlank()) { toast("متنی نیست"); return@sBtn }
            try {
                startActivity(Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://translate.google.com/?sl=auto&tl=fa&text=${Uri.encode(t)}")))
            } catch (_: Exception) { toast("مرورگر نیست") }
        }
        resultPanel.addView(secondary)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        root.addView(top)
        root.addView(pickView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "کادر بکشید یا روی خط‌ها بزنید"
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            textSize = 12.5f
            setPadding(0, dp(7), 0, dp(5))
        })
        if (isScreen) {
            root.button("خواندن کل صفحه", Color.parseColor("#334155")) {
                if (!pickView.busy) runOcr(bmp, Rect(0, 0, bmp.width, bmp.height))
            }
        }
        root.addView(resultPanel)
        setContentView(root)

        updateChips()
        pickView.onTap = {
            val sel = pickView.lines.filter { it.selected }
            showText(if (sel.isNotEmpty()) sel else pickView.lines)
        }
        pickView.onCrop = { runOcr(bmp, it) }
        if (!isScreen) runOcr(bmp, pickView.area)
    }

    private fun updateChips() {
        chips.forEachIndexed { i, c ->
            c.background = if (i == Ocr.mode(this)) round(18, SKY, BLUE)
            else round(18, Color.parseColor("#334155"))
        }
    }

    private fun showText(lines: List<Line>) {
        val text = lines.joinToString("\n") { it.text }
        resultEdit.setText(text)
        emptyHint.visibility = if (text.isBlank()) View.VISIBLE else View.GONE
        if (resultPanel.visibility != View.VISIBLE && text.isNotBlank()) {
            resultPanel.visibility = View.VISIBLE
            resultPanel.slideUp()
        }
    }

    private fun runOcr(full: Bitmap, region: Rect) {
        pickView.lines = emptyList()
        pickView.area = region
        pickView.busy = true
        resultEdit.setText("")
        emptyHint.visibility = View.GONE
        thread {
            val part = try {
                Bitmap.createBitmap(full, region.left, region.top, region.width(), region.height())
            } catch (_: Exception) {
                runOnUiThread { pickView.busy = false; toast("ناحیه نامعتبر") }
                return@thread
            }
            val lines = runCatching { Ocr.read(applicationContext, part) }
                .getOrElse {
                    runOnUiThread { pickView.busy = false; toast("خطا: ${it.message}") }
                    return@thread
                }
            val qr = Ocr.readQr(part)
            runOnUiThread {
                pickView.busy = false
                lines.forEach { it.box.offset(region.left, region.top) }
                pickView.lines = lines
                var final = lines.joinToString("\n") { it.text }
                if (qr != null) final = if (final.isBlank()) qr else "$qr\n\n$final"
                resultEdit.setText(final)
                emptyHint.visibility = if (final.isBlank()) View.VISIBLE else View.GONE
                if (final.isNotBlank()) {
                    pickView.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    if (resultPanel.visibility != View.VISIBLE) {
                        resultPanel.visibility = View.VISIBLE
                        resultPanel.slideUp()
                    }
                } else toast("متنی پیدا نشد")
            }
        }
    }

    private fun smart() {
        val raw = resultEdit.text.toString()
        if (raw.isBlank()) { toast("متنی نیست"); return }
        val text = raw.map {
            when (it) {
                in '۰'..'۹' -> '0' + (it - '۰')
                in '٠'..'٩' -> '0' + (it - '٠')
                else -> it
            }
        }.joinToString("")
        val found = mutableListOf<Pair<String, String>>()
        fun collect(p: java.util.regex.Pattern, t: (String) -> String) {
            val m = p.matcher(text)
            while (m.find()) found.add((m.group() ?: continue) to t(m.group()!!))
        }
        collect(Patterns.EMAIL_ADDRESS) { "mailto:$it" }
        collect(Patterns.WEB_URL) { if (it.startsWith("http")) it else "https://$it" }
        collect(Patterns.PHONE) { "tel:$it" }
        Regex("""(?:\+98|0)?9\d{9}""").findAll(text).forEach {
            found.add(it.value to "tel:${it.value}")
        }
        val unique = found.distinctBy { it.first }
            .filter { !it.second.startsWith("tel:") || it.first.count(Char::isDigit) >= 7 }
        if (unique.isEmpty()) { toast("موردی پیدا نشد"); return }
        AlertDialog.Builder(this)
            .setTitle("موارد پیدا شده")
            .setItems(unique.map { it.first }.toTypedArray()) { _, i ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(unique[i].second)))
                } catch (_: Exception) { copy(unique[i].first) }
            }
            .setNegativeButton("بستن", null).show()
    }

    private fun saveTxt() {
        val text = resultEdit.text.toString()
        if (text.isBlank()) { toast("متنی نیست"); return }
        try {
            val file = File(cacheDir, "textyar_${System.currentTimeMillis()}.txt")
            FileOutputStream(file).use { it.write(text.toByteArray(Charsets.UTF_8)) }
            val uri = FileProvider.getUriForFile(this, "app.matn.files", file)
            startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                "ذخیره فایل"
            ))
            toast("فایل آماده شد")
        } catch (_: Exception) { toast("خطا در ساخت فایل") }
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}
