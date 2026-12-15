package com.gamechargepro.app

import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.core.widget.doAfterTextChanged

class MainActivity : Base() {
    private var query = ""

    override fun build() {
        val db = DB.h

        // ----- top bar -----
        val top = row()
        loadImg(db.get("logo"), 120)?.let { b ->
            top.addView(ImageView(this).apply { setImageBitmap(b) }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(10) })
        }
        // Hidden entrance to the admin panel: long-press the store name.
        top.addView(label(db.get("store_name", "GAME CHARGE PRO"), 22f, C.TEXT, true).apply {
            setOnLongClickListener { go(AdminLoginActivity::class.java); true }
        }, LinearLayout.LayoutParams(0, W, 1f))
        val unseen = db.unseenNotices()
        top.addView(label(if (unseen > 0) "🔔 $unseen" else "🔔", 16f).apply {
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener { go(NotificationsActivity::class.java) }
        })
        top.addView(label(tr("FR", "عربي"), 13f, C.TEXT, true).apply {
            background = shape(C.CARD2, 20)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener {
                Prefs.lang = if (Prefs.lang == "ar") "fr" else "ar"
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(Prefs.lang))
            }
        })
        add(top, 0)

        // ----- offer banner -----
        val offer = db.get("offer")
        if (offer.isNotBlank()) {
            add(label("🔥 $offer", 15f, C.TEXT, true).apply {
                background = grad(C.PURPLE, C.BLUE, 16)
                setPadding(dp(16), dp(14), dp(16), dp(14))
            }, 14)
        }

        // ----- search + games -----
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val search = field("🔍 " + tr("ابحث عن لعبة...", "Rechercher un jeu..."), query)
        search.doAfterTextChanged { query = it.toString(); fill(box) }
        add(search, 14)
        add(box, 0)
        fill(box)

        // ----- bottom actions -----
        val u = if (Prefs.userId != 0L) db.user(Prefs.userId) else null
        if (Prefs.userId != 0L && u == null) Prefs.userId = 0L
        val bar = row()
        bar.addView(btn("🧾 " + tr("طلباتي", "Commandes"), false) { go(MyOrdersActivity::class.java) },
            LinearLayout.LayoutParams(0, W, 1f).apply { marginEnd = dp(6) })
        bar.addView(btn((if (u != null) "👤 " else "🔑 ") + (if (u != null) tr("حسابي", "Compte") else tr("دخول", "Connexion")), false) {
            if (u != null) {
                confirm(tr("تسجيل الخروج من ${u.name}؟", "Se déconnecter de ${u.name} ?")) { Prefs.userId = 0L; rebuild() }
            } else go(AuthActivity::class.java)
        }, LinearLayout.LayoutParams(0, W, 1f).apply { marginEnd = dp(6) })
        bar.addView(btn("📞 " + tr("اتصل بنا", "Contact"), false) {
            val c = db.get("contact").ifBlank { tr("لم تتم إضافة معلومات التواصل بعد.", "Aucune information de contact pour le moment.") }
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle(tr("تواصل معنا", "Contactez-nous")).setMessage(c)
                .setPositiveButton("OK", null).show()
        }, LinearLayout.LayoutParams(0, W, 1f))
        add(bar, 18)
    }

    private fun fill(box: LinearLayout) {
        box.removeAllViews()
        val q = query.trim().lowercase()
        val gs = DB.h.games(false).filter { q.isEmpty() || it.name.lowercase().contains(q) }
        if (gs.isEmpty()) {
            box.addView(label(tr("لا توجد ألعاب", "Aucun jeu trouvé"), 14f, C.MUTED).apply { setPadding(0, dp(20), 0, 0) })
        }
        for (g in gs) {
            val n = DB.h.pkgs(g.id, true).size
            val c = card()
            val r = row()
            r.addView(gameIcon(g, 64))
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(14), 0) }
            col.addView(label(g.name, 16f, C.TEXT, true))
            col.addView(label(n.toString() + " " + tr("باقة", "packs"), 12f, C.MUTED))
            r.addView(col, LinearLayout.LayoutParams(0, W, 1f))
            r.addView(label(tr("‹", "›"), 26f, C.MUTED))
            c.addView(r)
            c.setOnClickListener { go(GameActivity::class.java, g.id, "gid") }
            box.addView(c, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(10) })
        }
    }
}
