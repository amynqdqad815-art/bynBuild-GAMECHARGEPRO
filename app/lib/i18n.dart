import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';

class L {
  static final ValueNotifier<String> lang = ValueNotifier<String>('ar');

  static Future<void> init() async {
    final p = await SharedPreferences.getInstance();
    final l = p.getString('lang');
    if (l == 'ar' || l == 'fr') lang.value = l!;
  }

  static Future<void> set(String l) async {
    lang.value = l;
    final p = await SharedPreferences.getInstance();
    await p.setString('lang', l);
  }

  static String t(String k) => _s[lang.value]?[k] ?? _s['ar']?[k] ?? k;
  static String err(String code) => _s[lang.value]?['e_$code'] ?? _s['ar']?['e_$code'] ?? code;
  static String status(String s) => t('s_$s');
}

const Map<String, Map<String, String>> _s = {
  'ar': {
    'login': 'تسجيل الدخول', 'register': 'إنشاء حساب', 'name': 'الاسم', 'email': 'البريد الإلكتروني',
    'phone': 'الهاتف', 'password': 'كلمة المرور (8 أحرف على الأقل)', 'have_account': 'لديك حساب؟ سجّل الدخول',
    'no_account': 'ليس لديك حساب؟ أنشئ واحداً',
    'home': 'الرئيسية', 'orders': 'طلباتي', 'notifications': 'الإشعارات', 'profile': 'حسابي',
    'search': 'ابحث عن لعبة', 'games': 'الألعاب', 'offers': 'العروض والتخفيضات', 'latest': 'أحدث المنتجات',
    'recent': 'آخر الطلبات المنفّذة', 'packages': 'اختر الباقة', 'player_id': 'معرّف اللاعب (Player ID / UID)',
    'payment_method': 'وسيلة الدفع', 'summary': 'ملخص الطلب', 'confirm': 'تأكيد الطلب', 'total': 'الإجمالي',
    'game': 'اللعبة', 'package': 'الباقة', 'order_no': 'رقم الطلب', 'status': 'الحالة',
    'upload_proof': 'رفع إثبات الدفع', 'cancel_order': 'إلغاء الطلب', 'pay_to': 'بيانات الدفع',
    'pay_hint': 'حوّل المبلغ المطلوب ثم ارفع صورة الإثبات. لا يُعتبر الطلب مدفوعاً إلا بعد تحقق الإدارة من وصول المبلغ.',
    'proof_received': 'تم استلام الإثبات وهو قيد المراجعة. لن يبدأ الشحن قبل التحقق.',
    'proof_uploaded': 'تم رفع الإثبات', 'admin_note': 'ملاحظة الإدارة',
    'no_data': 'لا توجد بيانات', 'logout': 'تسجيل الخروج', 'language': 'اللغة', 'support': 'الدعم الفني',
    'send': 'إرسال', 'message': 'اكتب رسالتك', 'save': 'حفظ', 'saved': 'تم الحفظ', 'retry': 'إعادة المحاولة',
    'support_reply': 'رد الدعم', 'no_reply': 'بانتظار الرد', 'order_created': 'تم إنشاء الطلب',
    's_pending_payment': 'بانتظار الدفع', 's_payment_review': 'مراجعة الدفع', 's_paid': 'تم التحقق من الدفع',
    's_processing': 'قيد التنفيذ', 's_completed': 'تم الشحن', 's_rejected': 'مرفوض', 's_cancelled': 'ملغى',
    'e_invalid_credentials': 'البريد أو كلمة المرور غير صحيحة', 'e_email_taken': 'هذا البريد مسجّل مسبقاً',
    'e_invalid_input': 'تحقق من البيانات المدخلة', 'e_account_banned': 'هذا الحساب محظور',
    'e_network_error': 'تعذّر الاتصال بالخادم', 'e_api_url_not_configured': 'عنوان الخادم غير مضبوط في التطبيق',
    'e_package_not_available': 'هذه الباقة غير متاحة حالياً', 'e_payment_method_not_available': 'وسيلة الدفع غير متاحة',
    'e_cannot_cancel': 'لا يمكن إلغاء هذا الطلب', 'e_order_not_accepting_proof': 'هذا الطلب لا يقبل إثباتاً الآن',
  },
  'fr': {
    'login': 'Connexion', 'register': 'Créer un compte', 'name': 'Nom', 'email': 'E-mail',
    'phone': 'Téléphone', 'password': 'Mot de passe (8 caractères min.)', 'have_account': 'Déjà un compte ? Connexion',
    'no_account': "Pas de compte ? Inscrivez-vous",
    'home': 'Accueil', 'orders': 'Commandes', 'notifications': 'Notifications', 'profile': 'Profil',
    'search': 'Rechercher un jeu', 'games': 'Jeux', 'offers': 'Offres et promotions', 'latest': 'Nouveautés',
    'recent': 'Dernières commandes livrées', 'packages': 'Choisir un pack', 'player_id': 'ID joueur (Player ID / UID)',
    'payment_method': 'Moyen de paiement', 'summary': 'Récapitulatif', 'confirm': 'Confirmer la commande', 'total': 'Total',
    'game': 'Jeu', 'package': 'Pack', 'order_no': 'N° de commande', 'status': 'Statut',
    'upload_proof': 'Envoyer la preuve de paiement', 'cancel_order': 'Annuler la commande', 'pay_to': 'Coordonnées de paiement',
    'pay_hint': "Effectuez le virement puis envoyez la preuve. La commande n'est considérée payée qu'après vérification par l'administration.",
    'proof_received': "Preuve reçue, en cours de vérification. Aucune recharge avant validation.",
    'proof_uploaded': 'Preuve envoyée', 'admin_note': "Note de l'administration",
    'no_data': 'Aucune donnée', 'logout': 'Déconnexion', 'language': 'Langue', 'support': 'Support',
    'send': 'Envoyer', 'message': 'Votre message', 'save': 'Enregistrer', 'saved': 'Enregistré', 'retry': 'Réessayer',
    'support_reply': 'Réponse du support', 'no_reply': 'En attente de réponse', 'order_created': 'Commande créée',
    's_pending_payment': 'En attente de paiement', 's_payment_review': 'Paiement en vérification', 's_paid': 'Paiement vérifié',
    's_processing': 'En cours', 's_completed': 'Rechargé', 's_rejected': 'Refusée', 's_cancelled': 'Annulée',
    'e_invalid_credentials': 'E-mail ou mot de passe incorrect', 'e_email_taken': 'Cet e-mail est déjà utilisé',
    'e_invalid_input': 'Vérifiez les données saisies', 'e_account_banned': 'Ce compte est bloqué',
    'e_network_error': 'Impossible de joindre le serveur', 'e_api_url_not_configured': "L'adresse du serveur n'est pas configurée",
    'e_package_not_available': "Ce pack n'est plus disponible", 'e_payment_method_not_available': "Moyen de paiement indisponible",
    'e_cannot_cancel': 'Cette commande ne peut pas être annulée', 'e_order_not_accepting_proof': "Cette commande n'accepte plus de preuve",
  },
};
