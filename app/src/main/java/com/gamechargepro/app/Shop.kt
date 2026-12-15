package com.gamechargepro.app

import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog

// ===================== packages of one game =====================
class GameActivity : Base() {
    private val gid: Long get() = intent.getLongExtra("gid", 0L)
    override val title: String get() = DB.h.gameById(gid)?.name ?: ""

    override fun build() {
        val g = DB.h.gameById(gid)
        if (g == null) { finish(); return }
        val head = row()
        head.addView(gameIcon(g, 72))
        head.addView(label(tr("اختر باقة الشحن", "Choisissez votre pack"), 15f, C.MUTED).apply { setPadding(dp(14), 0, 0, 0) })
        add(head, 12)
        val ps = DB.h.pkgs(gid, true)
        if (ps.isEmpty()) add(label(tr("لا توجد باقات متاحة حالياً", "Aucun pack disponible"), 15f, C.MUTED), 20)
        for (p in ps) {
            val c = card()
            val r = row()
            r.addView(label(p.label, 16f, C.TEXT, true), LinearLayout.LayoutParams(0, W, 1f))
            r.addView(label(dzd(p.price), 16f, C.BLUE, true))
            c.addView(r)
            c.setOnClickListener { order(p) }
            add(c)
        }
    }

    private fun order(p: Pkg) {
        val u = if (Prefs.userId != 0L) DB.h.user(Prefs.userId) else null
        if (u == null) {
            toast(tr("سجّل الدخول أولاً", "Connectez-vous d'abord"))
            go(AuthActivity::class.java)
            return
        }
        if (u.banned) { toast(tr("هذا الحساب محظور", "Ce compte est bloqué")); return }
        go(OrderActivity::class.java, p.id, "pid")
    }
}

// ===================== new order =====================
class OrderActivity : Base() {
    override val title: String get() = tr("تفاصيل الطلب", "Détails de la commande")
    override val autoRefresh: Boolean get() = false

    private var proof = ""
    private var preview: LinearLayout? = null

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val p = saveImage(uri, "proofs")
            if (p != null) { proof = p; showProof() } else toast(tr("تعذر تحميل الصورة", "Image impossible à charger"))
        }
    }

    private fun showProof() {
        val box = preview ?: return
        box.removeAllViews()
        val b = loadImg(proof, 400) ?: return
        box.addView(ImageView(this).apply { setImageBitmap(b); adjustViewBounds = true }, LinearLayout.LayoutParams(M, dp(220)))
    }

    override fun build() {
        val p = DB.h.pkg(intent.getLongExtra("pid", 0L))
        val g = if (p != null) DB.h.gameById(p.gameId) else null
        val u = DB.h.user(Prefs.userId)
        if (p == null || g == null || u == null) { finish(); return }

        val s = card()
        s.addView(kv(tr("اللعبة", "Jeu"), g.name))
        s.addView(kv(tr("الباقة", "Pack"), p.label))
        s.addView(kv(tr("السعر", "Prix"), dzd(p.price)))
        s.addView(kv(tr("الحساب", "Compte"), u.name))
        add(s, 12)

        val pid = field("Player ID / UID")
        add(label("Player ID / UID", 13f, C.MUTED), 16)
        add(pid, 4)

        val methods = DB.h.methods(true)
        if (methods.isEmpty()) {
            add(label(tr("لا توجد وسائل دفع متاحة حالياً. حاول لاحقاً.", "Aucun moyen de paiement disponible pour le moment."), 14f, C.WARN), 20)
            return
        }
        add(label(tr("وسيلة الدفع", "Moyen de paiement"), 13f, C.MUTED), 16)
        val group = RadioGroup(this)
        val info = label("", 14f, C.TEXT).apply {
            setTextIsSelectable(true); background = shape(C.CARD2, 12); setPadding(dp(14), dp(12), dp(14), dp(12)); visibility = View.GONE
        }
        val ids = ArrayList<Int>()
        for (m in methods) {
            val rb = RadioButton(this).apply { text = m.name; setTextColor(C.TEXT); id = View.generateViewId() }
            ids.add(rb.id)
            group.addView(rb)
        }
        group.setOnCheckedChangeListener { _, checked ->
            val m = methods[ids.indexOf(checked)]
            info.text = m.info.ifBlank { tr("(لم يضف المدير معلومات الدفع بعد)", "(informations non renseignées)") }
            info.visibility = View.VISIBLE
        }
        add(group, 4)
        add(info, 6)

        add(label(tr("إثبات الدفع (صورة)", "Preuve de paiement (image)"), 13f, C.MUTED), 16)
        add(btn("📎 " + tr("رفع صورة إثبات الدفع", "Joindre la preuve de paiement"), false) { pick.launch("image/*") }, 4)
        val pv = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        preview = pv
        add(pv, 8)
        showProof()
        add(label(tr("لا يُعتبر الطلب مدفوعاً إلا بعد مراجعة المدير وتأكيده.", "La commande n'est payée qu'après vérification par l'administrateur."), 12f, C.MUTED), 12)

        add(btn("✅ " + tr("إرسال الطلب", "Envoyer la commande")) {
            val player = pid.text.toString().trim()
            val idx = ids.indexOf(group.checkedRadioButtonId)
            if (player.length < 3) { toast(tr("أدخل Player ID صحيحاً", "Entrez un Player ID valide")); return@btn }
            if (idx < 0) { toast(tr("اختر وسيلة الدفع", "Choisissez un moyen de paiement")); return@btn }
            val m = methods[idx]
            val details = g.name + "\n" + p.label + "\n" + dzd(p.price) + "\nPlayer ID: " + player + "\n" + m.name +
                "\n" + (if (proof.isEmpty()) tr("بدون إثبات دفع (سيبقى في انتظار الدفع)", "Sans preuve (restera en attente)") else tr("مع إثبات الدفع", "Avec preuve de paiement"))
            confirm(details) {
                val o = DB.h.createOrder(u, p, g.name, player, m.name, proof)
                if (o == null) {
                    toast(tr("تعذر إنشاء الطلب", "Création impossible"))
                } else {
                    AlertDialog.Builder(this).setTitle("✅")
                        .setMessage(tr("تم إرسال طلبك.\nرقم الطلب: ${o.code}", "Commande envoyée.\nN° de commande : ${o.code}"))
                        .setCancelable(false)
                        .setPositiveButton("OK") { _, _ -> go(OrderDetailActivity::class.java, o.id); finish() }
                        .show()
                }
            }
        }, 20)
    }
}

// ===================== my orders =====================
class MyOrdersActivity : Base() {
    override val title: String get() = tr("طلباتي", "Mes commandes")

    override fun build() {
        if (Prefs.userId == 0L) { go(AuthActivity::class.java); finish(); return }
        val os = DB.h.orders(Prefs.userId)
        if (os.isEmpty()) add(label(tr("لا توجد طلبات بعد", "Aucune commande"), 15f, C.MUTED), 20)
        for (o in os) add(orderCard(o) { go(OrderDetailActivity::class.java, o.id) })
    }
}

// ===================== order detail (customer view + admin actions) =====================
class OrderDetailActivity : Base() {
    override val title: String get() = tr("تفاصيل الطلب", "Détail de la commande")
    private val oid: Long get() = intent.getLongExtra("id", 0L)

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val p = saveImage(uri, "proofs")
            if (p != null) DB.h.setProof(oid, p) else toast(tr("تعذر تحميل الصورة", "Image impossible à charger"))
        }
    }

    override fun build() {
        val o = DB.h.order(oid)
        val admin = Session.admin
        // users can only open their own orders
        if (o == null || (!admin && o.userId != Prefs.userId)) { finish(); return }

        val c = card()
        val r = row()
        r.addView(label(o.code, 18f, C.TEXT, true), LinearLayout.LayoutParams(0, W, 1f))
        r.addView(chip(St.label(o.status), St.color(o.status)))
        c.addView(r)
        c.addView(kv(tr("اللعبة", "Jeu"), o.game))
        c.addView(kv(tr("الباقة", "Pack"), o.pkg))
        c.addView(kv(tr("السعر", "Prix"), dzd(o.price)))
        c.addView(kv("Player ID", o.playerId))
        c.addView(kv(tr("وسيلة الدفع", "Paiement"), o.method))
        c.addView(kv(tr("التاريخ", "Date"), fmtDate(o.created)))
        if (admin) {
            val u = DB.h.user(o.userId)
            if (u != null) {
                c.addView(kv(tr("الزبون", "Client"), u.name))
                c.addView(kv(tr("الهاتف", "Téléphone"), u.phone))
            }
        }
        add(c, 12)

        if (admin) add(btn("📋 " + tr("نسخ Player ID", "Copier le Player ID"), false) { copyText(o.playerId) })

        add(label(tr("إثبات الدفع", "Preuve de paiement"), 13f, C.MUTED), 16)
        val b = loadImg(o.proof, 600)
        if (b != null) add(ImageView(this).apply { setImageBitmap(b); adjustViewBounds = true }, 6)
        else add(label(tr("لم يتم رفع إثبات الدفع", "Aucune preuve envoyée"), 14f, C.WARN), 6)

        if (!admin) {
            if (o.note.isNotBlank()) {
                add(label(tr("ملاحظة من المتجر", "Message du magasin"), 13f, C.MUTED), 16)
                add(label(o.note, 14f, C.TEXT).apply { background = shape(C.CARD2, 12); setPadding(dp(14), dp(12), dp(14), dp(12)) }, 6)
            }
            if (o.status == St.PENDING || o.status == St.REVIEW) {
                add(btn("📎 " + (if (o.proof.isEmpty()) tr("رفع إثبات الدفع", "Envoyer la preuve") else tr("استبدال إثبات الدفع", "Remplacer la preuve")), false) {
                    pick.launch("image/*")
                }, 14)
            }
            return
        }

        // ---------- admin actions ----------
        val note = field(tr("ملاحظة للزبون", "Note pour le client"), o.note, lines = 2)
        add(note, 16)
        add(btn("💾 " + tr("حفظ الملاحظة", "Enregistrer la note"), false) {
            DB.h.setNote(o.id, note.text.toString().trim()); toast(tr("تم الحفظ", "Enregistré"))
        })
        fun change(s: String) {
            DB.h.setStatus(o.id, s, note.text.toString().trim())
            rebuild()
        }
        if (o.status == St.PENDING || o.status == St.REVIEW) {
            add(btn("✅ " + tr("تأكيد الدفع (Paid)", "Confirmer le paiement (Paid)")) { change(St.PAID) }, 14)
        }
        if (o.status == St.PAID) {
            add(btn("⚙️ " + tr("جاري الشحن (Processing)", "Recharge en cours (Processing)")) { change(St.PROC) }, 10)
        }
        if (o.status == St.PAID || o.status == St.PROC) {
            add(btn("🎉 COMPLETED") {
                confirm(tr("هل أتممت الشحن فعلاً داخل اللعبة؟", "Avez-vous bien effectué la recharge dans le jeu ?")) { change(St.DONE) }
            }, 10)
        }
        if (o.status != St.DONE && o.status != St.REJ) {
            add(btn("❌ " + tr("رفض الطلب", "Refuser la commande"), false) {
                confirm(tr("رفض هذا الطلب؟", "Refuser cette commande ?")) { change(St.REJ) }
            }, 10)
        }
    }
}

// ===================== notifications =====================
class NotificationsActivity : Base() {
    override val title: String get() = tr("الإشعارات", "Notifications")

    override fun build() {
        val ns = DB.h.notices()
        if (ns.isNotEmpty()) Prefs.seenNotice = ns.maxOf { it.id }
        if (ns.isEmpty()) add(label(tr("لا توجد إشعارات", "Aucune notification"), 15f, C.MUTED), 20)
        for (n in ns) {
            val c = card()
            c.addView(label(n.text, 15f, C.TEXT))
            c.addView(label(fmtDate(n.created), 11f, C.MUTED).apply { setPadding(0, dp(6), 0, 0) })
            add(c)
        }
    }
}
