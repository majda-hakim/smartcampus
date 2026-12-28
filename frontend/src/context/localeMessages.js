export const messages = {
  fr: {
    home: 'Accueil', rooms: 'Salles', bookings: 'Mes réservations', allBookings: 'Réservations',
    dashboard: 'Tableau de bord',
    admin: 'Administration', profile: 'Mon profil', login: 'Connexion', register: 'Inscription',
    logout: 'Déconnexion', language: 'Langue', themeLight: 'Activer le thème clair',
    themeDark: 'Activer le thème sombre', notifications: 'Notifications', markRead: 'Marquer comme lue',
    noNotifications: 'Aucune notification', profileTitle: 'Mon profil', save: 'Enregistrer',
    emailNotifications: 'Recevoir les notifications par e-mail',
    notificationsUnavailable: 'Notifications momentanément indisponibles.',
    student: 'Étudiant', teacher: 'Enseignant', faculty: 'Enseignant', administrator: 'Administrateur',
  },
  ar: {
    home: 'الرئيسية', rooms: 'القاعات', bookings: 'حجوزاتي', allBookings: 'الحجوزات',
    dashboard: 'لوحة التحكم',
    admin: 'الإدارة', profile: 'ملفي الشخصي', login: 'تسجيل الدخول', register: 'إنشاء حساب',
    logout: 'تسجيل الخروج', language: 'اللغة', themeLight: 'تفعيل الوضع الفاتح',
    themeDark: 'تفعيل الوضع الداكن', notifications: 'الإشعارات', markRead: 'وضع علامة مقروء',
    noNotifications: 'لا توجد إشعارات', profileTitle: 'ملفي الشخصي', save: 'حفظ',
    emailNotifications: 'تلقي الإشعارات عبر البريد الإلكتروني',
    notificationsUnavailable: 'الإشعارات غير متاحة مؤقتًا.',
    student: 'طالب', teacher: 'أستاذ', faculty: 'أستاذ', administrator: 'مسؤول',
  },
}

export function translate(key, locale = 'fr') {
  return messages[locale]?.[key] || messages.fr[key] || key
}
