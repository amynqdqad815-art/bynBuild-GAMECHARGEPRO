package com.gamechargepro.app

import android.text.InputType

class AuthActivity : Base() {
    private var register = false

    override val title: String
        get() = if (register) tr("إنشاء حساب", "Créer un compte") else tr("تسجيل الدخول", "Connexion")

    override fun build() {
        val name = field(tr("الاسم", "Nom"))
        val phone = field(tr("رقم الهاتف", "Numéro de téléphone"), type = InputType.TYPE_CLASS_PHONE)
        val pass = field(tr("كلمة المرور (6 أحرف على الأقل)", "Mot de passe (6 caractères min.)"), type = PASS)
        if (register) add(name)
        add(phone)
        add(pass)
        add(btn(if (register) tr("إنشاء الحساب", "Créer le compte") else tr("دخول", "Se connecter")) {
            val ph = phone.text.toString().trim()
            val pw = pass.text.toString()
            if (!Regex("^[0-9+]{8,15}$").matches(ph)) { toast(tr("رقم هاتف غير صالح", "Numéro invalide")); return@btn }
            if (pw.length < 6) { toast(tr("كلمة المرور قصيرة", "Mot de passe trop court")); return@btn }
            if (register) {
                val n = name.text.toString().trim()
                if (n.length < 2) { toast(tr("أدخل اسمك", "Entrez votre nom")); return@btn }
                val id = DB.h.register(n, ph, pw)
                if (id < 0) { toast(tr("هذا الرقم مسجل مسبقاً", "Ce numéro existe déjà")); return@btn }
                Prefs.userId = id
                finish()
            } else {
                val u = DB.h.login(ph, pw)
                if (u == null) { toast(tr("بيانات الدخول غير صحيحة", "Identifiants incorrects")); return@btn }
                if (u.banned) { toast(tr("هذا الحساب محظور", "Ce compte est bloqué")); return@btn }
                Prefs.userId = u.id
                finish()
            }
        }, 16)
        add(btn(if (register) tr("لدي حساب بالفعل", "J'ai déjà un compte") else tr("إنشاء حساب جديد", "Créer un nouveau compte"), false) {
            register = !register
            rebuild()
        })
    }
}
