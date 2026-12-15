package com.gamechargepro.app

import android.net.Uri
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ===================== login / first-run password creation =====================
// The admin password is NOT stored in the code: it is chosen by the owner on first
// use and kept only as a salted PBKDF2 hash.
class AdminLoginActivity : Base() {
    override val title: String get() = tr("لوحة الإدارة", "Espace administrateur")

    override fun build() {
        val db = DB.h
        if (db.get("admin_hash").isEmpty()) {
            add(label(tr("أول استخدام: أنشئ كلمة مرور المدير (8 أحرف على الأقل) ولا تشاركها مع أحد.",
                "Première utilisation : créez le mot de passe administrateur (8 caractères min.)."), 14f, C.MUTED), 12)
            val p1 = field(tr("كلمة المرور", "Mot de passe"), type = PASS)
            val p2 = field(tr("تأكيد كلمة المرور", "Confirmer le mot de passe"), type = PASS)
            add(p1, 14); add(p2)
            add(btn(tr("إنشاء", "Créer")) {
                val a = p1.text.toString()
                if (a.length < 8) { toast(tr("كلمة المرور قصيرة", "Mot de passe trop court")); return@btn }
                if (a != p2.text.toString()) { toast(tr("غير متطابقتين", "Les mots de passe diffèrent")); return@btn }
                val s = Sec.salt()
                db.put("admin_salt", s)
                db.put("admin_hash", Sec.hash(a, s))
                Session.admin = true
                go(AdminActivity::class.java)
                finish()
            }, 16)
        } else {
            val p = field(tr("كلمة مرور المدير", "Mot de passe administrateur"), type = PASS)
            add(p, 14)
            add(btn(tr("دخول", "Entrer")) {
                val now = System.currentTimeMillis()
                if (now < Session.lockUntil) { toast(tr("محاولات كثيرة، انتظر دقيقة", "Trop d'essais, attendez 1 minute")); return@btn }
                val ok = Sec.same(Sec.hash(p.text.toString(), db.get("admin_salt")), db.get("admin_hash"))
                if (ok) {
                    Session.fails = 0
                    Session.admin = true
                    go(AdminActivity::class.java)
                    finish()
                } else {
                    Session.fails++
                    if (Session.fails >= 5) { Session.lockUntil = now + 60000; Session.fails = 0 }
                    toast(tr("كلمة المرور خاطئة", "Mot de passe incorrect"))
                }
            }, 16)
        }
    }
}

abstract class AdminBase : Base() {
    override fun allowed(): Boolean = Session.admin
}

// ===================== dashboard =====================
class AdminActivity : AdminBase() {
    override val title: String get() = "SUPER ADMIN"

    override fun build() {
        val s = DB.h.stats()
        val c = card()
        c.addView(label(tr("طلبات تحتاج معالجة", "Commandes à traiter"), 13f, C.MUTED))
        c.addView(label(s.todo.toString(), 28f, if (s.todo > 0) C.WARN else C.OK, true))
        add(c, 12)

        item("📦 " + tr("الألعاب والباقات", "Jeux et packs"), AdminGamesActivity::class.java)
        item("🧾 " + tr("الطلبات", "Commandes"), AdminOrdersActivity::class.java)
        item("💰 " + tr("الأرباح والإحصائيات", "Ventes et bénéfices"), AdminStatsActivity::class.java)
        item("👥 " + tr("المستخدمون", "Utilisateurs"), AdminUsersActivity::class.java)
        item("💳 " + tr("وسائل الدفع", "Moyens de paiement"), AdminPayActivity::class.java)
        item("⚙️ " + tr("إعدادات المتجر", "Paramètres du magasin"), AdminSettingsActivity::class.java)
        item("🔔 " + tr("إرسال إشعار", "Envoyer une notification"), AdminNoticeActivity::class.java)
        item("💾 " + tr("النسخ الاحتياطي", "Sauvegarde"), AdminBackupActivity::class.java)
        add(btn("🔑 " + tr("تغيير كلمة المرور", "Changer le mot de passe"), false) { changePass() }, 16)
        add(btn("🚪 " + tr("خروج من لوحة الإدارة", "Quitter l'administration"), false) { Session.admin = false; finish() })
    }

    private fun item(t: String, c: Class<*>) { add(btn(t, false) { go(c) }) }

    private fun changePass() {
        val old = field(tr("كلمة المرور الحالية", "Mot de passe actuel"), type = PASS)
        val n1 = field(tr("كلمة المرور الجديدة", "Nouveau mot de passe"), type = PASS)
        val n2 = field(tr("تأكيد الجديدة", "Confirmer"), type = PASS)
        form(tr("تغيير كلمة المرور", "Changer le mot de passe"), listOf(old, n1, n2)) {
            val db = DB.h
            when {
                !Sec.same(Sec.hash(old.text.toString(), db.get("admin_salt")), db.get("admin_hash")) -> { toast(tr("كلمة المرور الحالية خاطئة", "Mot de passe actuel incorrect")); false }
                n1.text.length < 8 -> { toast(tr("8 أحرف على الأقل", "8 caractères minimum")); false }
                n1.text.toString() != n2.text.toString() -> { toast(tr("غير متطابقتين", "Les mots de passe diffèrent")); false }
                else -> {
                    val s = Sec.salt()
                    db.put("admin_salt", s); db.put("admin_hash", Sec.hash(n1.text.toString(), s))
                    toast(tr("تم التغيير", "Modifié")); true
                }
            }
        }
    }
}

// ===================== games =====================
class AdminGamesActivity : AdminBase() {
    override val title: String get() = tr("إدارة الألعاب", "Gestion des jeux")
    private var picked = ""
    private var pickedLabel: TextView? = null

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val p = saveImage(uri, "games")
            if (p != null) { picked = p; pickedLabel?.text = "✔ " + tr("تم اختيار صورة", "Image choisie") }
        }
    }

    override fun build() {
        add(btn("＋ " + tr("إضافة لعبة", "Ajouter un jeu")) { edit(null) }, 12)
        for (g in DB.h.games()) {
            val c = card()
            val r = row()
            r.addView(gameIcon(g, 48))
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
            col.addView(label(g.name, 15f, C.TEXT, true))
            if (!g.visible) col.addView(label(tr("مخفية", "Masqué"), 12f, C.WARN))
            r.addView(col, LinearLayout.LayoutParams(0, W, 1f))
            r.addView(label("✏️", 20f).apply { setPadding(dp(10), dp(6), dp(10), dp(6)); setOnClickListener { edit(g) } })
            r.addView(label("🗑", 20f).apply {
                setPadding(dp(10), dp(6), dp(4), dp(6))
                setOnClickListener {
                    confirm(tr("حذف اللعبة وجميع باقاتها؟", "Supprimer ce jeu et ses packs ?")) { DB.h.deleteGame(g.id); rebuild() }
                }
            })
            c.addView(r)
            c.setOnClickListener { go(AdminPackagesActivity::class.java, g.id, "gid") }
            add(c)
        }
    }

    private fun edit(g: Game?) {
        picked = g?.image ?: ""
        val name = field(tr("اسم اللعبة", "Nom du jeu"), g?.name ?: "")
        val emoji = field(tr("رمز (Emoji) بدل الصورة", "Emoji (si pas d'image)"), g?.emoji ?: "🎮")
        val imgBtn = btn(tr("اختيار صورة", "Choisir une image"), false) { pick.launch("image/*") }
        val lbl = label(if (picked.isNotEmpty()) "✔ " + tr("تم اختيار صورة", "Image choisie") else "", 12f, C.MUTED)
        pickedLabel = lbl
        val vis = sw(tr("ظاهرة للزبائن", "Visible pour les clients"), g?.visible ?: true)
        form(if (g == null) tr("إضافة لعبة", "Ajouter un jeu") else tr("تعديل اللعبة", "Modifier le jeu"), listOf(name, emoji, imgBtn, lbl, vis)) {
            val n = name.text.toString().trim()
            if (n.isEmpty()) {
                toast(tr("أدخل الاسم", "Entrez le nom")); false
            } else {
                DB.h.saveGame(g?.id ?: 0L, n, emoji.text.toString().ifBlank { "🎮" }, picked, vis.isChecked)
                rebuild(); true
            }
        }
    }
}

class AdminPackagesActivity : AdminBase() {
    private val gid: Long get() = intent.getLongExtra("gid", 0L)
    override val title: String get() = DB.h.gameById(gid)?.name ?: ""

    override fun build() {
        add(btn("＋ " + tr("إضافة باقة", "Ajouter un pack")) { edit(null) }, 12)
        for (p in DB.h.pkgs(gid, false)) {
            val c = card()
            val r = row()
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(label(p.label, 15f, C.TEXT, true))
            col.addView(label(tr("السعر: ", "Prix : ") + dzd(p.price) + "  |  " + tr("التكلفة: ", "Coût : ") + dzd(p.cost), 12f, C.MUTED))
            if (!p.visible) col.addView(label(tr("مخفية", "Masqué"), 12f, C.WARN))
            r.addView(col, LinearLayout.LayoutParams(0, W, 1f))
            r.addView(label("✏️", 20f).apply { setPadding(dp(10), dp(6), dp(10), dp(6)); setOnClickListener { edit(p) } })
            r.addView(label("🗑", 20f).apply {
                setPadding(dp(10), dp(6), dp(4), dp(6))
                setOnClickListener { confirm(tr("حذف الباقة؟", "Supprimer ce pack ?")) { DB.h.deletePkg(p.id); rebuild() } }
            })
            c.addView(r)
            add(c)
        }
    }

    private fun edit(p: Pkg?) {
        val label = field(tr("اسم الباقة (مثال: 110 Diamonds)", "Nom du pack (ex : 110 Diamonds)"), p?.label ?: "")
        val price = field(tr("السعر بالدينار DZD", "Prix en DZD"), p?.price?.toString() ?: "", android.text.InputType.TYPE_CLASS_NUMBER)
        val cost = field(tr("تكلفتك (لحساب الربح)", "Votre coût (pour le bénéfice)"), p?.cost?.toString() ?: "", android.text.InputType.TYPE_CLASS_NUMBER)
        val vis = sw(tr("ظاهرة للزبائن", "Visible pour les clients"), p?.visible ?: true)
        form(if (p == null) tr("إضافة باقة", "Ajouter un pack") else tr("تعديل الباقة", "Modifier le pack"), listOf(label, price, cost, vis)) {
            val l = label.text.toString().trim()
            val pr = price.text.toString().toIntOrNull()
            val co = cost.text.toString().toIntOrNull() ?: 0
            if (l.isEmpty() || pr == null || pr <= 0) {
                toast(tr("تحقق من الاسم والسعر", "Vérifiez le nom et le prix")); false
            } else {
                DB.h.savePkg(p?.id ?: 0L, gid, l, pr, co, vis.isChecked)
                rebuild(); true
            }
        }
    }
}

// ===================== orders =====================
class AdminOrdersActivity : AdminBase() {
    override val title: String get() = tr("الطلبات", "Commandes")
    private var filter: String? = null

    override fun build() {
        val uid = intent.getLongExtra("uid", 0L)
        val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val r = row()
        val opts = listOf<String?>(null) + St.all
        for (s in opts) {
            val sel = s == filter
            val ch = label(if (s == null) tr("الكل", "Tous") else St.label(s), 13f, C.TEXT, true).apply {
                background = shape(if (sel) C.PURPLE else C.CARD2, 20)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener { filter = s; rebuild() }
            }
            r.addView(ch, LinearLayout.LayoutParams(W, W).apply { marginEnd = dp(8) })
        }
        hs.addView(r)
        add(hs, 12)

        val os = DB.h.orders(uid, filter)
        if (os.isEmpty()) add(label(tr("لا توجد طلبات", "Aucune commande"), 15f, C.MUTED), 20)
        for (o in os) {
            val name = DB.h.user(o.userId)?.name ?: ""
            add(orderCard(o, "  •  $name") { go(OrderDetailActivity::class.java, o.id) })
        }
    }
}

// ===================== stats =====================
class AdminStatsActivity : AdminBase() {
    override val title: String get() = tr("الأرباح والإحصائيات", "Ventes et bénéfices")

    override fun build() {
        val s = DB.h.stats()
        stat(tr("إجمالي المبيعات (الطلبات المكتملة)", "Total des ventes (commandes terminées)"), dzd(s.sales), C.BLUE)
        stat(tr("الأرباح", "Bénéfices"), dzd(s.profit), C.OK)
        stat(tr("عدد الطلبات", "Nombre de commandes"), s.total.toString(), C.TEXT)
        stat(tr("الطلبات المكتملة", "Commandes terminées"), s.done.toString(), C.OK)
        stat(tr("الطلبات المرفوضة", "Commandes refusées"), s.rej.toString(), C.BAD)
        add(label(tr("الأرباح = السعر − التكلفة للطلبات المكتملة فقط.", "Bénéfice = prix − coût, commandes terminées uniquement."), 12f, C.MUTED), 14)
    }

    private fun stat(k: String, v: String, color: Int) {
        val c = card()
        c.addView(label(k, 13f, C.MUTED))
        c.addView(label(v, 24f, color, true))
        add(c, 12)
    }
}

// ===================== users =====================
class AdminUsersActivity : AdminBase() {
    override val title: String get() = tr("المستخدمون", "Utilisateurs")

    override fun build() {
        val us = DB.h.users()
        if (us.isEmpty()) add(label(tr("لا يوجد مستخدمون", "Aucun utilisateur"), 15f, C.MUTED), 20)
        for (u in us) {
            val c = card()
            val r = row()
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(label(u.name, 15f, C.TEXT, true))
            col.addView(label(u.phone + "  •  " + DB.h.orders(u.id).size + " " + tr("طلب", "cmd"), 12f, C.MUTED))
            r.addView(col, LinearLayout.LayoutParams(0, W, 1f))
            if (u.banned) r.addView(chip(tr("محظور", "Bloqué"), C.BAD))
            c.addView(r)
            val a = row()
            a.addView(btn("🧾 " + tr("طلباته", "Commandes"), false) { go(AdminOrdersActivity::class.java, u.id, "uid") },
                LinearLayout.LayoutParams(0, W, 1f).apply { marginEnd = dp(6) })
            a.addView(btn(if (u.banned) tr("إلغاء الحظر", "Débloquer") else tr("حظر", "Bloquer"), false) {
                DB.h.setBan(u.id, !u.banned); rebuild()
            }, LinearLayout.LayoutParams(0, W, 1f))
            c.addView(a, LinearLayout.LayoutParams(M, W).apply { topMargin = dp(8) })
            add(c)
        }
    }
}

// ===================== payment methods =====================
class AdminPayActivity : AdminBase() {
    override val title: String get() = tr("وسائل الدفع", "Moyens de paiement")

    override fun build() {
        add(label(tr("فعّل وسيلة الدفع وأضف معلوماتها (رقم الحساب / RIP / الاسم). لن تظهر للزبائن إلا الوسائل المفعّلة.",
            "Activez un moyen de paiement et ajoutez ses informations (compte / RIP / nom). Seuls les moyens activés sont visibles."), 13f, C.MUTED), 12)
        add(btn("＋ " + tr("إضافة وسيلة دفع", "Ajouter un moyen de paiement")) { edit(null) })
        for (m in DB.h.methods(false)) {
            val c = card()
            val r = row()
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(label(m.name, 15f, C.TEXT, true))
            col.addView(label(if (m.info.isBlank()) tr("(بدون معلومات)", "(sans informations)") else m.info, 12f, C.MUTED))
            r.addView(col, LinearLayout.LayoutParams(0, W, 1f))
            r.addView(chip(if (m.enabled) tr("مفعّلة", "Activé") else tr("متوقفة", "Désactivé"), if (m.enabled) C.OK else C.CARD2))
            r.addView(label("✏️", 20f).apply { setPadding(dp(10), dp(6), dp(10), dp(6)); setOnClickListener { edit(m) } })
            r.addView(label("🗑", 20f).apply {
                setPadding(dp(6), dp(6), dp(4), dp(6))
                setOnClickListener { confirm(tr("حذف وسيلة الدفع؟", "Supprimer ce moyen de paiement ?")) { DB.h.deleteMethod(m.id); rebuild() } }
            })
            c.addView(r)
            add(c)
        }
    }

    private fun edit(m: PayMethod?) {
        val name = field(tr("الاسم (BaridiMob, CCP...)", "Nom (BaridiMob, CCP...)"), m?.name ?: "")
        val info = field(tr("معلومات الدفع التي ستظهر للزبون", "Informations de paiement affichées au client"), m?.info ?: "", lines = 4)
        val en = sw(tr("مفعّلة", "Activé"), m?.enabled ?: false)
        form(if (m == null) tr("إضافة وسيلة دفع", "Ajouter") else tr("تعديل وسيلة الدفع", "Modifier"), listOf(name, info, en)) {
            val n = name.text.toString().trim()
            if (n.isEmpty()) {
                toast(tr("أدخل الاسم", "Entrez le nom")); false
            } else {
                DB.h.saveMethod(m?.id ?: 0L, n, info.text.toString().trim(), en.isChecked)
                rebuild(); true
            }
        }
    }
}

// ===================== store settings =====================
class AdminSettingsActivity : AdminBase() {
    override val title: String get() = tr("إعدادات المتجر", "Paramètres du magasin")
    override val autoRefresh: Boolean get() = false

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val p = saveImage(uri, "logo")
            if (p != null) { DB.h.put("logo", p); toast(tr("تم تغيير الشعار", "Logo modifié")) }
        }
    }

    override fun build() {
        val db = DB.h
        val name = field(tr("اسم المتجر", "Nom du magasin"), db.get("store_name", "GAME CHARGE PRO"))
        val contact = field(tr("معلومات التواصل (هاتف، واتساب، فيسبوك...)", "Contact (téléphone, WhatsApp, Facebook...)"), db.get("contact"), lines = 3)
        val offer = field(tr("نص العرض (اتركه فارغاً لإخفائه)", "Texte de l'offre (vide = masqué)"), db.get("offer"))
        add(label(tr("اسم المتجر", "Nom du magasin"), 13f, C.MUTED), 12)
        add(name, 4)
        add(label(tr("معلومات التواصل", "Contact"), 13f, C.MUTED), 14)
        add(contact, 4)
        add(label(tr("العروض", "Offres"), 13f, C.MUTED), 14)
        add(offer, 4)
        add(btn("🖼 " + tr("تغيير الشعار", "Changer le logo"), false) { pick.launch("image/*") }, 14)
        add(btn("💾 " + tr("حفظ", "Enregistrer")) {
            db.put("store_name", name.text.toString().trim().ifEmpty { "GAME CHARGE PRO" })
            db.put("contact", contact.text.toString().trim())
            db.put("offer", offer.text.toString().trim())
            toast(tr("تم الحفظ", "Enregistré"))
        }, 16)
    }
}

// ===================== notifications =====================
class AdminNoticeActivity : AdminBase() {
    override val title: String get() = tr("إرسال إشعار", "Envoyer une notification")

    override fun build() {
        val t = field(tr("نص الإشعار", "Texte de la notification"), lines = 3)
        add(t, 12)
        add(btn("📣 " + tr("إرسال", "Envoyer")) {
            val s = t.text.toString().trim()
            if (s.isEmpty()) { toast(tr("اكتب نص الإشعار", "Écrivez le texte")); return@btn }
            DB.h.addNotice(s); rebuild()
        }, 12)
        for (n in DB.h.notices()) {
            val c = card()
            c.addView(label(n.text, 14f, C.TEXT))
            val r = row()
            r.addView(label(fmtDate(n.created), 11f, C.MUTED), LinearLayout.LayoutParams(0, W, 1f))
            r.addView(label("🗑", 18f).apply { setOnClickListener { DB.h.deleteNotice(n.id); rebuild() } })
            c.addView(r)
            add(c)
        }
    }
}

// ===================== backup / restore =====================
class AdminBackupActivity : AdminBase() {
    override val title: String get() = tr("النسخ الاحتياطي", "Sauvegarde")
    override val autoRefresh: Boolean get() = false

    private val create = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            try {
                DB.h.readableDatabase
                contentResolver.openOutputStream(uri)?.use { out -> DB.h.dbFile().inputStream().use { it.copyTo(out) } }
                toast(tr("تم حفظ النسخة الاحتياطية", "Sauvegarde enregistrée"))
            } catch (e: Exception) {
                toast(tr("فشل النسخ الاحتياطي", "Échec de la sauvegarde"))
            }
        }
    }

    private val open = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restore(uri)
    }

    override fun build() {
        add(label(tr("احفظ نسخة من قاعدة البيانات (المنتجات، الطلبات، المستخدمون، الإعدادات) في مكان آمن، مثل Google Drive أو ذاكرة الهاتف.",
            "Enregistrez une copie de la base de données (produits, commandes, utilisateurs, paramètres) dans un endroit sûr."), 14f, C.MUTED), 12)
        add(btn("💾 " + tr("حفظ نسخة احتياطية", "Créer une sauvegarde")) {
            create.launch("gamechargepro-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".db")
        }, 14)
        add(btn("♻️ " + tr("استرجاع نسخة", "Restaurer une sauvegarde"), false) { open.launch(arrayOf("*/*")) })
        add(label(tr("ملاحظة: صور إثبات الدفع محفوظة داخل التطبيق ولا تدخل ضمن ملف النسخة.",
            "Note : les images de preuve restent dans l'application et ne sont pas incluses dans le fichier."), 12f, C.MUTED), 14)
    }

    private fun restore(uri: Uri) {
        confirm(tr("سيتم استبدال جميع البيانات الحالية. متابعة؟", "Toutes les données actuelles seront remplacées. Continuer ?")) {
            try {
                val tmp = File(cacheDir, "restore.db")
                contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                val head = ByteArray(15)
                tmp.inputStream().use { it.read(head) }
                if (String(head) != "SQLite format 3") {
                    toast(tr("ملف غير صالح", "Fichier invalide")); return@confirm
                }
                val h = DB.h
                val f = h.dbFile()
                h.close()
                tmp.copyTo(f, overwrite = true)
                File(f.path + "-journal").delete()
                DB.h = Db(applicationContext)
                toast(tr("تم الاسترجاع", "Restauration terminée"))
            } catch (e: Exception) {
                DB.h = Db(applicationContext)
                toast(tr("فشل الاسترجاع", "Échec de la restauration"))
            }
        }
    }
}
