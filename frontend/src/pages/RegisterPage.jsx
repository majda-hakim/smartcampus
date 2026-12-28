import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { api, ROLES, useAuth } from '../context/AuthContext'
import { AuthLayout, FieldError, FormAlert, Icon, PasswordInput, SubmitButton } from './LoginPage'

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

const ROLE_OPTIONS = [
  { value: ROLES.STUDENT, label: 'Étudiant', hint: 'Réserver des espaces', icon: Icon.Cap },
]

const PASSWORD_RULES = [
  { id: 'length', label: '8 caractères min.', test: (p) => p.length >= 8 },
  { id: 'letter', label: 'Une lettre', test: (p) => /[A-Za-z]/.test(p) },
  { id: 'digit', label: 'Un chiffre', test: (p) => /\d/.test(p) },
  { id: 'mixed', label: 'Majuscule + symbole (recommandé)', test: (p) => /[A-Z]/.test(p) && /[^A-Za-z0-9]/.test(p) },
]

const STRENGTH = [
  { label: 'Très faible', color: '#dc2626' },
  { label: 'Faible', color: '#ea580c' },
  { label: 'Moyen', color: '#d97706' },
  { label: 'Bon', color: '#65a30d' },
  { label: 'Excellent', color: '#16a34a' },
]

function passwordScore(p) {
  if (!p) return 0
  let score = PASSWORD_RULES.filter((r) => r.test(p)).length
  if (p.length >= 12) score += 1
  return Math.min(score, 4)
}

function validate(form) {
  const e = {}
  const name = form.name.trim()
  if (!name) e.name = 'Le nom complet est obligatoire.'
  else if (name.length < 2 || name.length > 100) e.name = 'Le nom doit contenir entre 2 et 100 caractères.'

  if (!form.email.trim()) e.email = 'L\'email est obligatoire.'
  else if (!EMAIL_RE.test(form.email.trim())) e.email = 'Format d\'email invalide.'

  if (!form.password) e.password = 'Le mot de passe est obligatoire.'
  else if (form.password.length < 8) e.password = 'Au moins 8 caractères.'
  else if (!/[A-Za-z]/.test(form.password) || !/\d/.test(form.password))
    e.password = 'Le mot de passe doit contenir au moins une lettre et un chiffre.'

  if (!form.confirm) e.confirm = 'Veuillez confirmer le mot de passe.'
  else if (form.confirm !== form.password) e.confirm = 'Les mots de passe ne correspondent pas.'

  if (form.student_id.length > 50) e.student_id = '50 caractères maximum.'
  if (!form.academic_group_id) e.academic_group_id = 'Sélectionnez votre filière et votre classe.'
  return e
}

const FIELD_ORDER = ['name', 'email', 'password', 'confirm', 'student_id', 'academic_group_id']

export default function RegisterPage() {
  const { register, user, loading: sessionLoading } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const returnTo = location.state?.from
  const from = returnTo?.pathname || '/'

  const [form, setForm] = useState({
    name: '', email: '', password: '', confirm: '', role: ROLES.STUDENT,
    student_id: '', academic_group_id: '',
  })
  const [academicGroups, setAcademicGroups] = useState([])
  const [groupsLoading, setGroupsLoading] = useState(true)
  const [groupsError, setGroupsError] = useState('')
  const [touched, setTouched] = useState({})
  const [serverErrors, setServerErrors] = useState({})
  const [serverError, setServerError] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const refs = useRef({})

  useEffect(() => { document.title = 'Inscription · SmartCampus' }, [])

  useEffect(() => {
    let cancelled = false
    api.get('/academic-groups')
      .then(({ data }) => {
        if (!cancelled) setAcademicGroups(data.data)
      })
      .catch(() => {
        if (!cancelled) setGroupsError('Impossible de charger les filières et classes.')
      })
      .finally(() => {
        if (!cancelled) setGroupsLoading(false)
      })
    return () => { cancelled = true }
  }, [])

  const errors = useMemo(() => validate(form), [form])
  const fieldError = (f) => serverErrors[f] || (touched[f] ? errors[f] : undefined)
  const score = passwordScore(form.password)

  const update = (field) => (e) => {
    const value = e.target.value
    setForm((f) => ({ ...f, [field]: value }))
    if (serverErrors[field]) {
      setServerErrors((prev) => {
        const next = { ...prev }
        delete next[field]
        return next
      })
    }
    if (serverError) setServerError('')
  }
  const blur = (field) => () => setTouched((t) => ({ ...t, [field]: true }))
  const bindRef = (field) => (el) => { refs.current[field] = el }

  const handleSubmit = async (e) => {
    e.preventDefault()
    setTouched(Object.fromEntries(FIELD_ORDER.map((f) => [f, true])))
    const firstInvalid = FIELD_ORDER.find((f) => errors[f])
    if (firstInvalid) { refs.current[firstInvalid]?.focus(); return }

    setSubmitting(true)
    setServerError('')
    setServerErrors({})
    try {
      await register({
        name: form.name.trim(),
        email: form.email.trim(),
        password: form.password,
        role: form.role,
        student_id: form.student_id.trim() || null,
        academic_group_id: Number(form.academic_group_id),
      })
      navigate(from, { replace: true, state: returnTo?.state })
    } catch (err) {
      const fields = err.fieldErrors || {}
      if (err.response?.status === 409) fields.email = err.displayMessage
      setServerErrors(fields)
      setServerError(err.displayMessage || 'Inscription impossible.')
      const firstServerField = FIELD_ORDER.find((f) => fields[f])
      if (firstServerField) refs.current[firstServerField]?.focus()
    } finally {
      setSubmitting(false)
    }
  }

  if (!sessionLoading && user && !submitting) return <Navigate to={from} replace />

  const idLabel = form.role === ROLES.TEACHER ? 'Matricule enseignant' : 'Matricule / CNE'

  const textField = (field, label, icon, props = {}, optional = false) => {
    const FieldIcon = icon
    const err = fieldError(field)
    return (
      <div className="sc-auth-field">
        <label className="sc-auth-label" htmlFor={field}>
          {label}{optional && <span className="sc-opt">Facultatif</span>}
        </label>
        <div className="sc-auth-control">
          <FieldIcon className="sc-icon" />
          <input
            ref={bindRef(field)} id={field} name={field} className="sc-auth-input"
            value={form[field]} onChange={update(field)} onBlur={blur(field)}
            aria-invalid={!!err || undefined} aria-describedby={err ? `${field}-error` : undefined}
            {...props}
          />
        </div>
        <FieldError id={`${field}-error`} message={err} />
      </div>
    )
  }

  return (
    <AuthLayout>
      <div className="sc-auth-card sc-wide">
        <h2>Créer un compte</h2>
        <p className="sc-auth-sub">Rejoignez SmartCampus en moins d&apos;une minute.</p>

        <FormAlert>{serverError}</FormAlert>

        <form className="sc-auth-form" onSubmit={handleSubmit} noValidate>
          <fieldset className="sc-auth-roles">
            <legend>Je suis</legend>
            {ROLE_OPTIONS.map(({ value, label, hint, icon: RoleIcon }) => (
              <label key={value} className={`sc-auth-role${form.role === value ? ' sc-checked' : ''}`}>
                <input type="radio" name="role" value={value}
                  checked={form.role === value} onChange={update('role')} />
                <RoleIcon />
                <div><strong>{label}</strong><span>{hint}</span></div>
              </label>
            ))}
          </fieldset>

          {textField('name', 'Nom complet', Icon.User,
            { placeholder: 'Prénom Nom', autoComplete: 'name', autoFocus: true, maxLength: 100 })}

          {textField('email', 'Adresse email', Icon.Mail,
            { type: 'email', inputMode: 'email', placeholder: 'prenom.nom@ensa.ac.ma', autoComplete: 'email', maxLength: 200 })}

          <div className="sc-auth-field">
            <label className="sc-auth-label" htmlFor="password">Mot de passe</label>
            <PasswordInput
              id="password" inputRef={bindRef('password')} autoComplete="new-password"
              value={form.password} onChange={update('password')} onBlur={blur('password')}
              invalid={!!fieldError('password')}
              describedBy={`password-strength${fieldError('password') ? ' password-error' : ''}`}
            />
            <FieldError id="password-error" message={fieldError('password')} />
            <div className="sc-auth-strength" id="password-strength" aria-live="polite">
              <div className="sc-auth-meter" aria-hidden="true">
                {[1, 2, 3, 4].map((i) => (
                  <i key={i} style={{ background: form.password && i <= score ? STRENGTH[score].color : undefined }} />
                ))}
              </div>
              <ul className="sc-auth-rules">
                {form.password && (
                  <li style={{ color: STRENGTH[score].color, fontWeight: 600 }}>{STRENGTH[score].label}</li>
                )}
                {PASSWORD_RULES.map((r) => {
                  const ok = r.test(form.password)
                  return (
                    <li key={r.id} className={ok ? 'sc-ok' : undefined}>
                      {ok ? <Icon.Check width={13} height={13} /> : <span aria-hidden="true">•</span>}
                      {r.label}
                    </li>
                  )
                })}
              </ul>
            </div>
          </div>

          <div className="sc-auth-field">
            <label className="sc-auth-label" htmlFor="confirm">Confirmer le mot de passe</label>
            <PasswordInput
              id="confirm" inputRef={bindRef('confirm')} autoComplete="new-password"
              value={form.confirm} onChange={update('confirm')} onBlur={blur('confirm')}
              invalid={!!fieldError('confirm')}
              describedBy={fieldError('confirm') ? 'confirm-error' : undefined}
            />
            <FieldError id="confirm-error" message={fieldError('confirm')} />
          </div>

          <div className="sc-auth-row">
            {textField('student_id', idLabel, Icon.Id,
              { placeholder: form.role === ROLES.TEACHER ? 'ENS-0042' : 'R130000000', maxLength: 50 }, true)}
            <div className="sc-auth-field">
              <label className="sc-auth-label" htmlFor="academic_group_id">Filière et classe</label>
              <div className="sc-auth-control">
                <Icon.Building className="sc-icon" />
                <select
                  ref={bindRef('academic_group_id')}
                  id="academic_group_id"
                  name="academic_group_id"
                  className="sc-auth-input"
                  value={form.academic_group_id}
                  onChange={update('academic_group_id')}
                  onBlur={blur('academic_group_id')}
                  disabled={groupsLoading || academicGroups.length === 0}
                  aria-invalid={!!fieldError('academic_group_id') || undefined}
                  aria-describedby={fieldError('academic_group_id') ? 'academic_group_id-error' : undefined}
                >
                  <option value="">{groupsLoading ? 'Chargement…' : 'Choisir une classe'}</option>
                  {Object.entries(academicGroups.reduce((byDepartment, group) => {
                    byDepartment[group.department] = [...(byDepartment[group.department] || []), group]
                    return byDepartment
                  }, {})).map(([department, groups]) => (
                    <optgroup key={department} label={department}>
                      {groups.map((group) => (
                        <option key={group.id} value={group.id}>{group.code}</option>
                      ))}
                    </optgroup>
                  ))}
                </select>
              </div>
              {groupsError && <p className="sc-auth-field-error" role="alert">{groupsError}</p>}
              <FieldError id="academic_group_id-error" message={fieldError('academic_group_id')} />
            </div>
          </div>

          <SubmitButton loading={submitting} loadingText="Création du compte…">Créer mon compte</SubmitButton>
        </form>

        <div className="sc-auth-divider" />
        <p className="sc-auth-footer">
          Déjà inscrit ? <Link className="sc-auth-link" to="/login" state={{ from: location.state?.from }}>Se connecter</Link>
        </p>
      </div>
    </AuthLayout>
  )
}
