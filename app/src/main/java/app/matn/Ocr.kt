package app.matn

import android.content.Context
import android.graphics.*
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

object Ocr {

    // Modes: 0=English(MLKit), 1=Farsi+Kurdish+Eng, 2=Arabic+Eng, 3=Turkish+Eng, 4=More
    private val LANG_MAP = listOf(
        "eng",
        "fas+eng",
        "ara+eng",
        "tur+eng",
        "fas+ara+eng"
    )

    private var api: TessBaseAPI? = null
    private var loaded = ""

    fun mode(c: Context) = c.getSharedPreferences("textyar", 0).getInt("ocr_mode", 1)
    fun setMode(c: Context, m: Int) =
        c.getSharedPreferences("textyar", 0).edit().putInt("ocr_mode", m).apply()

    private fun fix(s: String) = s
        .replace('ي', 'ی')
        .replace('ك', 'ک')
        .replace('ة', 'ه')
        .trim()

    private fun preprocess(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix(floatArrayOf(
            0.3f, 0.59f, 0.11f, 0f, 0f,
            0.3f, 0.59f, 0.11f, 0f, 0f,
            0.3f, 0.59f, 0.11f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        ))
        val contrast = 1.32f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        cm.postConcat(ColorMatrix(floatArrayOf(
            contrast, 0f, 0f, 0f, translate,
            0f, contrast, 0f, 0f, translate,
            0f, 0f, contrast, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun scaleIfNeeded(src: Bitmap): Pair<Bitmap, Float> {
        val big = maxOf(src.width, src.height)
        return when {
            big > 1700 -> {
                val k = 1700f / big
                Bitmap.createScaledBitmap(src, (src.width * k).toInt().coerceAtLeast(1),
                    (src.height * k).toInt().coerceAtLeast(1), true) to k
            }
            big < 480 -> {
                val k = 1.7f
                Bitmap.createScaledBitmap(src, (src.width * k).toInt().coerceAtLeast(1),
                    (src.height * k).toInt().coerceAtLeast(1), true) to k
            }
            else -> src to 1f
        }
    }

    private fun engine(c: Context, langs: String): TessBaseAPI {
        api?.let {
            if (loaded == langs) return it
            it.recycle()
        }
        api = null
        val dir = File(c.filesDir, "tessdata").apply { mkdirs() }
        val needed = langs.split("+")
        for (lang in needed) {
            val dest = File(dir, "$lang.traineddata")
            if (!dest.exists()) {
                try {
                    val tmp = File(dir, "$lang.tmp")
                    c.assets.open("tessdata/$lang.traineddata").use { input ->
                        tmp.outputStream().use { input.copyTo(it) }
                    }
                    tmp.renameTo(dest)
                } catch (_: Exception) {}
            }
        }
        val tess = TessBaseAPI()
        if (!tess.init(c.filesDir.absolutePath, langs)) {
            tess.recycle()
            throw IllegalStateException("موتور OCR راه‌اندازی نشد")
        }
        tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        api = tess
        loaded = langs
        return tess
    }

    @Synchronized
    fun warm(c: Context) {
        try {
            if (mode(c) != 0) engine(c, LANG_MAP.getOrElse(mode(c)) { "fas+eng" })
        } catch (_: Exception) {}
    }

    @Synchronized
    fun read(c: Context, src: Bitmap): List<Line> {
        val (scaled, scale) = scaleIfNeeded(src)
        val processed = preprocess(scaled)
        val out = mutableListOf<Line>()

        fun add(text: String, box: Rect) {
            val clean = fix(text)
            if (clean.isNotBlank()) {
                out.add(Line(clean, Rect(
                    (box.left / scale).toInt(),
                    (box.top / scale).toInt(),
                    (box.right / scale).toInt(),
                    (box.bottom / scale).toInt()
                )))
            }
        }

        val m = mode(c)
        if (m == 0) {
            runMlKit(processed, ::add)
            return out
        }

        try {
            runMlKit(processed) { text, box ->
                val latin = text.count { it in 'A'..'Z' || it in 'a'..'z' || it.isDigit() }
                    .toFloat() / maxOf(1, text.length)
                if (latin > 0.55f) add(text, box)
            }
        } catch (_: Exception) {}

        val langs = LANG_MAP.getOrElse(m) { "fas+eng" }
        val tess = engine(c, langs)
        tess.setImage(processed)
        tess.getUTF8Text()
        val it = tess.resultIterator
        if (it != null) {
            val level = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
            it.begin()
            do {
                add(it.getUTF8Text(level) ?: "", it.getBoundingRect(level))
            } while (it.next(level))
            it.delete()
        }
        tess.clear()
        return out.distinctBy { "${it.box.centerX() / 18}_${it.box.centerY() / 18}_${it.text.take(10)}" }
    }

    private fun runMlKit(bmp: Bitmap, add: (String, Rect) -> Unit) {
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val res = Tasks.await(client.process(InputImage.fromBitmap(bmp, 0)))
            for (block in res.textBlocks) {
                for (line in block.lines) {
                    line.boundingBox?.let { add(line.text, it) }
                }
            }
        } finally {
            client.close()
        }
    }

    fun readQr(b: Bitmap): String? = try {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width, b.height, px)))).text
    } catch (_: Exception) {
        null
    }
}
