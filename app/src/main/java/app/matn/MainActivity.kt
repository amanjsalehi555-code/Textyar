package app.matn

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.core.content.FileProvider
import java.io.File
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {

    private val photoUri by lazy {
        FileProvider.getUriForFile(this, "app.matn.files", File(cacheDir, "capture.jpg"))
    }
    private val cameraLauncher = registerForActivityResult(TakePicture()) { if (it) openScan(photoUri) }
    private val galleryLauncher = registerForActivityResult(PickVisualMedia()) { it?.let(::openScan) }

    private fun openScan(uri: Uri) {
        startActivity(Intent(this, ScanActivity::class.java).setData(uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        thread { runCatching { Ocr.warm(applicationContext) } }

        val root = column(22)
        root.setBackgroundColor(BG)

        val title = TextView(this).apply {
            text = "تێکستیار"
            textSize = 34f
            setTextColor(SKY)
            setPadding(0, dp(8), 0, dp(2))
        }
        root.addView(title)
        title.fadeIn(0)

        val sub = TextView(this).apply {
            text = "Text Yar  •  استخراج هوشمند متن"
            textSize = 13.5f
            setTextColor(MUTED)
            setPadding(0, 0, 0, dp(22))
        }
        root.addView(sub)
        sub.fadeIn(60)

        fun card(icon: String, title: String, desc: String, c1: Int, c2: Int, delay: Long, action: () -> Unit) {
            val v = TextView(this).apply {
                text = "$icon   $title\n$desc"
                textSize = 16.5f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20), dp(18), dp(20), dp(18))
                background = round(20, c1, c2)
                elevation = dp(5).toFloat()
                setOnClickListener { action() }
                press()
            }
            root.addView(v, LinearLayout.LayoutParams(-1, -2).apply {
                setMargins(0, dp(7), 0, dp(7))
            })
            v.fadeIn(delay)
        }

        card("📷", "دوربین", "از نوشته عکس بگیرید", Color.parseColor("#0EA5E9"), BLUE, 100) {
            cameraLauncher.launch(photoUri)
        }
        card("🖼", "گالری", "متن عکس را استخراج کنید", Color.parseColor("#8B5CF6"), Color.parseColor("#6D28D9"), 160) {
            galleryLauncher.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        }
        card("📝", "یادداشت‌ها", "متن‌های ذخیره‌شده", Color.parseColor("#14B8A6"), Color.parseColor("#0F766E"), 220) {
            showList("notes")
        }
        card("🕘", "تاریخچه", "متن‌های کپی‌شده اخیر", Color.parseColor("#64748B"), Color.parseColor("#334155"), 280) {
            showList("history")
        }

        val div = View(this).apply { setBackgroundColor(Color.parseColor("#1E293B")) }
        root.addView(div, LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(18); bottomMargin = dp(14)
        })

        val accTitle = TextView(this).apply {
            text = "کپی از صفحه"
            textSize = 15.5f
            setTextColor(Color.WHITE)
        }
        root.addView(accTitle)
        accTitle.fadeIn(320)

        val accDesc = TextView(this).apply {
            text = "سرویس تێکستیار را در دسترسی‌پذیری روشن کنید و دکمه «کپی متن» را به پنل سریع اضافه کنید."
            textSize = 12.8f
            setTextColor(MUTED)
            setPadding(0, dp(4), 0, dp(10))
        }
        root.addView(accDesc)

        root.button("⚙  فعال‌سازی سرویس") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        val footer = TextView(this).apply {
            text = "نسخه ۴.۰  •  تێکستیار"
            textSize = 12f
            setTextColor(Color.parseColor("#475569"))
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(8))
        }
        root.addView(footer)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(BG)
            addView(root)
        })
    }

    private fun showList(key: String) {
        val items = Store.list(this, key)
        val isNotes = key == "notes"
        if (items.isEmpty()) {
            toast(if (isNotes) "یادداشتی نیست" else "تاریخچه‌ای نیست")
            return
        }
        val labels = items.map {
            val t = it.title.ifBlank { it.body.take(48).replace("\n", " ") }
            if (t.length > 52) t.take(49) + "…" else t
        }.toTypedArray()

        val b = AlertDialog.Builder(this)
            .setTitle(if (isNotes) "یادداشت‌ها" else "تاریخچه")
            .setItems(labels) { _, i ->
                if (isNotes) editNote(i) else copy(items[i].body)
            }
            .setNegativeButton("بستن", null)

        if (isNotes) b.setPositiveButton("جدید") { _, _ -> editNote(-1) }
        else b.setNeutralButton("پاک کردن") { _, _ ->
            AlertDialog.Builder(this)
                .setMessage("همه تاریخچه پاک شود؟")
                .setPositiveButton("بله") { _, _ -> Store.clear(this, "history"); toast("پاک شد") }
                .setNegativeButton("خیر", null).show()
        }
        b.show()
    }

    private fun editNote(index: Int) {
        val list = Store.list(this, "notes")
        val titleIn = EditText(this).apply {
            hint = "عنوان"
            setText(if (index >= 0) list[index].title else "")
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val bodyIn = EditText(this).apply {
            hint = "متن"
            minLines = 5
            setText(if (index >= 0) list[index].body else "")
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val box = column(6).apply {
            addView(titleIn)
            addView(bodyIn)
            button("📋 کپی") { copy(bodyIn.text.toString()) }
        }
        val d = AlertDialog.Builder(this)
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("ذخیره") { _, _ ->
                val item = Item(titleIn.text.toString().trim(), bodyIn.text.toString().trim())
                if (item.body.isBlank()) { toast("متن خالی است"); return@setPositiveButton }
                if (index >= 0) list[index] = item else list.add(0, item)
                Store.save(this, "notes", list)
                toast("ذخیره شد")
            }
            .setNegativeButton("انصراف", null)
        if (index >= 0) d.setNeutralButton("حذف") { _, _ ->
            list.removeAt(index); Store.save(this, "notes", list); toast("حذف شد")
        }
        d.show()
    }
}
