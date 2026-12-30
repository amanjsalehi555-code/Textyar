package app.matn

import android.app.Activity
import android.content.*
import android.graphics.Color
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

fun Activity.column(padding: Int = 24) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
    layoutDirection = View.LAYOUT_DIRECTION_RTL
}

fun LinearLayout.button(
    text: String,
    bg: Int = BLUE,
    onClick: () -> Unit
) = Button(context).also {
    it.text = text
    it.isAllCaps = false
    it.background = context.round(16, bg)
    it.stateListAnimator = null
    it.setTextColor(Color.WHITE)
    it.setOnClickListener { onClick() }
    it.press()
    addView(it, LinearLayout.LayoutParams(-1, context.dp(50)).apply {
        setMargins(0, context.dp(6), 0, context.dp(6))
    })
}

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

fun Context.vibrate(ms: Long = 28) {
    try {
        val v = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        if (Build.VERSION.SDK_INT >= 26) {
            v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(ms)
        }
    } catch (_: Exception) {}
}

fun Context.copy(text: String) {
    if (text.isBlank()) {
        toast("متنی برای کپی وجود ندارد")
        return
    }
    getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("textyar", text))
    Store.add(this, "history", "", text)
    vibrate()
    toast("کپی شد ✓")
}

data class Item(val title: String, val body: String, val time: Long = System.currentTimeMillis())

object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("textyar", Context.MODE_PRIVATE)

    fun list(c: Context, key: String): MutableList<Item> {
        val raw = prefs(c).getString(key, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Item(o.optString("t"), o.optString("b"), o.optLong("ts", 0))
            }
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun save(c: Context, key: String, items: List<Item>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().put("t", it.title).put("b", it.body).put("ts", it.time))
        }
        prefs(c).edit().putString(key, arr.toString()).apply()
    }

    fun add(c: Context, key: String, title: String, body: String) {
        if (body.isBlank()) return
        val list = list(c, key)
        list.add(0, Item(title, body))
        if (key == "history" && list.size > 80) {
            while (list.size > 80) list.removeAt(list.lastIndex)
        }
        save(c, key, list)
    }

    fun clear(c: Context, key: String) = save(c, key, emptyList())
}

class TtsHelper(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false

    private val locales = listOf(
        Locale("fa"), Locale("ckb"), Locale("ku"), Locale("ar"),
        Locale.US, Locale("tr"), Locale("fr"), Locale("de"), Locale("ru")
    )

    init {
        tts = TextToSpeech(context) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                for (loc in locales) {
                    val r = tts?.setLanguage(loc)
                    if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) {
                        break
                    }
                }
            }
        }
    }

    fun speak(text: String, langHint: Int = 1) {
        if (text.isBlank()) {
            context.toast("متنی برای خواندن نیست")
            return
        }
        if (!ready) {
            context.toast("موتور گفتار آماده نیست")
            return
        }
        val prefer = when (langHint) {
            0 -> Locale.US
            2 -> Locale("ar")
            else -> Locale("fa")
        }
        tts?.language = prefer
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "textyar")
        context.vibrate(18)
    }

    fun stop() = tts?.stop()
    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
