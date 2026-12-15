package com.gamechargepro.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

const val M = ViewGroup.LayoutParams.MATCH_PARENT
const val W = ViewGroup.LayoutParams.WRAP_CONTENT

object Prefs {
    private lateinit var sp: SharedPreferences
    fun init(c: Context) { sp = c.getSharedPreferences("gcp", Context.MODE_PRIVATE) }

    var lang: String
        get() = sp.getString("lang", "ar") ?: "ar"
        set(v) { sp.edit().putString("lang", v).apply() }
    var userId: Long
        get() = sp.getLong("uid", 0L)
        set(v) { sp.edit().putLong("uid", v).apply() }
    var seenNotice: Long
        get() = sp.getLong("seen", 0L)
        set(v) { sp.edit().putLong("seen", v).apply() }
}

/** Admin session lives in memory only: closing the app logs the admin out. */
object Session {
    var admin = false
    var fails = 0
    var lockUntil = 0L
}

fun tr(ar: String, fr: String): String = if (Prefs.lang == "ar") ar else fr
fun dzd(n: Int): String = String.format(Locale.US, "%,d", n).replace(',', ' ') + " DZD"
fun fmtDate(t: Long): String = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date(t))

object C {
    val BG = Color.parseColor("#0B0B1A")
    val CARD = Color.parseColor("#17172E")
    val CARD2 = Color.parseColor("#22223F")
    val BLUE = Color.parseColor("#2D6BFF")
    val PURPLE = Color.parseColor("#8B3DFF")
    val TEXT = Color.WHITE
    val MUTED = Color.parseColor("#9A9AB8")
    val OK = Color.parseColor("#22C55E")
    val WARN = Color.parseColor("#F59E0B")
    val BAD = Color.parseColor("#EF4444")
}

val PASS = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

object St {
    const val PENDING = "Pending"
    const val REVIEW = "Payment Review"
    const val PAID = "Paid"
    const val PROC = "Processing"
    const val DONE = "Completed"
    const val REJ = "Rejected"
    val all = listOf(PENDING, REVIEW, PAID, PROC, DONE, REJ)

    fun label(s: String): String = when (s) {
        PENDING -> tr("في انتظار الدفع", "En attente de paiement")
        REVIEW -> tr("مراجعة الدفع", "Vérification du paiement")
        PAID -> tr("تم تأكيد الدفع", "Paiement confirmé")
        PROC -> tr("جاري الشحن", "Recharge en cours")
        DONE -> tr("تم الشحن بنجاح", "Recharge réussie")
        else -> tr("مرفوض", "Refusé")
    }

    fun color(s: String): Int = when (s) {
        PENDING -> C.WARN
        REVIEW -> C.BLUE
        PAID, PROC -> C.PURPLE
        DONE -> C.OK
        else -> C.BAD
    }
}

// ---------------- view helpers ----------------
fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
fun Context.toast(s: String) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show() }

fun Context.shape(color: Int, r: Int = 16): GradientDrawable =
    GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

fun Context.grad(c1: Int, c2: Int, r: Int = 16): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(c1, c2)).apply { cornerRadius = dp(r).toFloat() }

fun Context.label(t: String, size: Float = 14f, color: Int = C.TEXT, bold: Boolean = false): TextView =
    TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

fun Context.btn(t: String, primary: Boolean = true, onClick: () -> Unit): Button =
    Button(this).apply {
        text = t; setTextColor(C.TEXT); isAllCaps = false; textSize = 15f; stateListAnimator = null
        background = if (primary) grad(C.BLUE, C.PURPLE, 14) else shape(C.CARD2, 14)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        setOnClickListener { onClick() }
    }

fun Context.field(h: String, value: String = "", type: Int = InputType.TYPE_CLASS_TEXT, lines: Int = 1): EditText =
    EditText(this).apply {
        hint = h; setText(value)
        inputType = if (lines > 1) type or InputType.TYPE_TEXT_FLAG_MULTI_LINE else type
        if (lines > 1) { minLines = lines; gravity = Gravity.TOP or Gravity.START }
        setTextColor(C.TEXT); setHintTextColor(C.MUTED); textSize = 15f
        background = shape(C.CARD2, 12)
        setPadding(dp(14), dp(12), dp(14), dp(12))
    }

fun Context.card(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = shape(C.CARD, 16)
    setPadding(dp(16), dp(14), dp(16), dp(14))
}

fun Context.row(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

fun Context.chip(t: String, color: Int): TextView =
    label(t, 12f, Color.WHITE, true).apply {
        background = shape(color, 20)
        setPadding(dp(10), dp(4), dp(10), dp(4))
    }

fun Context.sw(t: String, on: Boolean): SwitchCompat =
    SwitchCompat(this).apply { text = t; isChecked = on; setTextColor(C.TEXT) }

fun Context.kv(k: String, v: String): View = row().apply {
    addView(label(k, 13f, C.MUTED), LinearLayout.LayoutParams(0, W, 0.4f))
    addView(label(v, 14f, C.TEXT, true), LinearLayout.LayoutParams(0, W, 0.6f))
    setPadding(0, dp(4), 0, dp(4))
}

fun Context.form(title: String, views: List<View>, okText: String = tr("حفظ", "Enregistrer"), onOk: () -> Boolean) {
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(8), dp(20), 0)
    }
    for (v in views) box.addView(v, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(8) })
    val sv = ScrollView(this).apply { addView(box) }
    val d = AlertDialog.Builder(this).setTitle(title).setView(sv)
        .setPositiveButton(okText, null)
        .setNegativeButton(tr("إلغاء", "Annuler"), null).create()
    d.setOnShowListener {
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { if (onOk()) d.dismiss() }
    }
    d.show()
}

fun Context.confirm(msg: String, onYes: () -> Unit) {
    AlertDialog.Builder(this).setMessage(msg)
        .setPositiveButton(tr("نعم", "Oui")) { _, _ -> onYes() }
        .setNegativeButton(tr("لا", "Non"), null).show()
}

fun Context.copyText(t: String) {
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("gcp", t))
    toast(tr("تم النسخ", "Copié"))
}

// ---------------- images (stored privately in the app's internal storage) ----------------
fun loadImg(path: String, max: Int = 512): Bitmap? {
    if (path.isEmpty()) return null
    val f = File(path)
    if (!f.exists()) return null
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, o)
    var s = 1
    while (o.outWidth / s > max * 2 || o.outHeight / s > max * 2) s *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
}

fun Context.saveImage(uri: Uri, dir: String): String? {
    try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1
        while (o.outWidth / s > 2000 || o.outHeight / s > 2000) s *= 2
        val bmp = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
        } ?: return null
        val d = File(filesDir, dir).apply { mkdirs() }
        val f = File(d, UUID.randomUUID().toString() + ".jpg")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        return f.absolutePath
    } catch (e: Exception) {
        return null
    }
}

fun Context.gameIcon(g: Game, size: Int): View {
    val pal = listOf(
        C.BLUE to C.PURPLE, Color.parseColor("#00B4DB") to C.BLUE, C.PURPLE to Color.parseColor("#FF4DA6"),
        Color.parseColor("#06B6D4") to C.PURPLE, C.BLUE to Color.parseColor("#22D3EE"), Color.parseColor("#7C3AED") to Color.parseColor("#2563EB")
    )
    val p = pal[(g.id % pal.size).toInt()]
    val fl = FrameLayout(this)
    fl.background = grad(p.first, p.second, 16)
    fl.clipToOutline = true
    val img = loadImg(g.image, dp(size))
    if (img != null) {
        fl.addView(ImageView(this).apply { setImageBitmap(img); scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(M, M))
    } else {
        fl.addView(label(g.emoji, size / 2.2f).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(M, M))
    }
    fl.layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
    return fl
}

fun Context.orderCard(o: Order, extra: String = "", click: () -> Unit): View {
    val c = card()
    val r = row()
    r.addView(label(o.code, 15f, C.TEXT, true), LinearLayout.LayoutParams(0, W, 1f))
    r.addView(chip(St.label(o.status), St.color(o.status)))
    c.addView(r)
    c.addView(label(o.game + " — " + o.pkg, 14f, C.TEXT).apply { setPadding(0, dp(6), 0, 0) })
    c.addView(label(dzd(o.price) + "  •  " + fmtDate(o.created) + extra, 12f, C.MUTED).apply { setPadding(0, dp(4), 0, 0) })
    c.setOnClickListener { click() }
    return c
}

// ---------------- base screen ----------------
abstract class Base : AppCompatActivity() {
    lateinit var content: LinearLayout
    private var built = false

    open val title: String get() = ""
    open val autoRefresh: Boolean get() = true
    open fun allowed(): Boolean = true
    abstract fun build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = C.BG
        window.navigationBarColor = C.BG
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(28))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(C.BG); isFillViewport = true; addView(content)
        })
    }

    override fun onResume() {
        super.onResume()
        if (!allowed()) { finish(); return }
        if (!built || autoRefresh) { built = true; rebuild() }
    }

    fun rebuild() {
        content.removeAllViews()
        if (title.isNotEmpty()) header(title)
        build()
    }

    private fun header(t: String) {
        val r = row()
        r.addView(label(tr("→", "←"), 22f, C.TEXT, true).apply {
            setPadding(dp(4), dp(4), dp(16), dp(4))
            setOnClickListener { finish() }
        })
        r.addView(label(t, 20f, C.TEXT, true))
        content.addView(r)
    }

    fun add(v: View, top: Int = 10): View {
        content.addView(v, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(top) })
        return v
    }

    fun go(c: Class<*>, id: Long = 0L, key: String = "id") {
        val i = Intent(this, c)
        if (id != 0L) i.putExtra(key, id)
        startActivity(i)
    }
}
