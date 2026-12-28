import { useEffect, useState } from 'react'
import { useAuth } from '../context/AuthContext'
import { useLocale } from '../context/LocaleContext'
import PageShell from '../components/PageShell'

export default function ProfilePage() {
  const { user, updateProfile } = useAuth()
  const { t } = useLocale()
  const [form, setForm] = useState({
    name: user?.name || '',
    student_id: user?.student_id || '',
    department: user?.department || '',
    current_password: '',
    new_password: '',
    email_notifications_enabled: user?.email_notifications_enabled !== false,
  })
  const [status, setStatus] = useState({ error: '', success: '' })
  const [saving, setSaving] = useState(false)

  useEffect(() => { document.title = `${t('profileTitle')} · SmartCampus` }, [t])

  const set = (field) => (event) => {
    const value = event.target.type === 'checkbox' ? event.target.checked : event.target.value
    setForm((previous) => ({ ...previous, [field]: value }))
  }

  const submit = async (event) => {
    event.preventDefault()
    setStatus({ error: '', success: '' })
    setSaving(true)
    try {
      await updateProfile({
        name: form.name.trim(),
        student_id: form.student_id.trim(),
        department: form.department.trim(),
        current_password: form.current_password || null,
        new_password: form.new_password || null,
        email_notifications_enabled: form.email_notifications_enabled,
      })
      setForm((previous) => ({ ...previous, current_password: '', new_password: '' }))
      setStatus({ error: '', success: 'Profil mis à jour.' })
    } catch (error) {
      setStatus({ error: error.displayMessage || 'Impossible de mettre à jour le profil.', success: '' })
    } finally {
      setSaving(false)
    }
  }

  return (
    <PageShell title={t('profileTitle')} subtitle="Gérez vos informations et vos préférences de notification.">
      <form className="sh-card sh-card-body" onSubmit={submit} style={{ display: 'grid', gap: '1rem', maxWidth: 720 }}>
        {status.error && <div className="sh-alert sh-alert-danger" role="alert">{status.error}</div>}
        {status.success && <div className="sh-alert sh-alert-success" role="status">{status.success}</div>}
        <label className="sh-field">Nom complet
          <input className="sh-input" value={form.name} onChange={set('name')} required minLength={2} maxLength={100} />
        </label>
        <label className="sh-field">Matricule
          <input className="sh-input" value={form.student_id} onChange={set('student_id')} maxLength={50} />
        </label>
        <label className="sh-field">Département
          <input className="sh-input" value={form.department} onChange={set('department')} maxLength={100} />
        </label>
        <label className="sh-check">
          <input type="checkbox" checked={form.email_notifications_enabled} onChange={set('email_notifications_enabled')} />
          <span>{t('emailNotifications')}</span>
        </label>
        <fieldset style={{ border: 0, padding: 0, display: 'grid', gap: '.75rem' }}>
          <legend>Changer le mot de passe</legend>
          <label className="sh-field">Mot de passe actuel
            <input className="sh-input" type="password" autoComplete="current-password"
              value={form.current_password} onChange={set('current_password')} />
          </label>
          <label className="sh-field">Nouveau mot de passe
            <input className="sh-input" type="password" autoComplete="new-password"
              value={form.new_password} onChange={set('new_password')} minLength={8} />
          </label>
        </fieldset>
        <button type="submit" className="sh-btn sh-btn-primary" disabled={saving}>
          {saving ? 'Enregistrement…' : t('save')}
        </button>
      </form>
    </PageShell>
  )
}
