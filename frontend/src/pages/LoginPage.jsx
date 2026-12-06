/* eslint-disable react-refresh/only-export-components, react/prop-types --
   Composants partagés des pages d'authentification (pas de paquet prop-types dans le projet). */
import { useEffect, useRef, useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/* ══════════════════════════════════════════════════════════════════════════
   Styles partagés des pages d'authentification (préfixe sc-auth-)
   Conteneur en position fixe : indépendant de la mise en page globale.
   ══════════════════════════════════════════════════════════════════════════ */
export const authStyles = `
.sc-auth {
  --sc-navy: #0b1f4b;
  --sc-navy-2: #132e6b;
  --sc-primary: #2152d9;
  --sc-primary-hover: #1a43b8;
  --sc-primary-ring: rgba(33, 82, 217, .18);
  --sc-gold: #f5b82e;
  --sc-text: #0f172a;
  --sc-muted: #64748b;
  --sc-border: #dbe2ee;
  --sc-bg: #f4f7fc;
  --sc-danger: #dc2626;
  --sc-danger-bg: #fef2f2;
  --sc-success: #16a34a;
  --sc-warning: #d97706;
  position: fixed; inset: 0; overflow-y: auto;
  display: grid; grid-template-columns: minmax(0, 1.05fr) minmax(0, 1fr);
  background: var(--sc-bg); color: var(--sc-text); color-scheme: light;
  font-family: Inter, system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif;
  text-align: left; line-height: 1.5; z-index: 1;
}
.sc-auth *, .sc-auth *::before, .sc-auth *::after { box-sizing: border-box; }

/* ── Panneau de marque ─────────────────────────────────────────────────── */
.sc-auth-brand {
  position: sticky; top: 0; min-height: 100vh; overflow: hidden;
  display: flex; flex-direction: column; justify-content: space-between;
  padding: clamp(2rem, 4vw, 3.5rem); color: #fff;
  background:
    radial-gradient(circle at 85% 10%, rgba(245,184,46,.22), transparent 38%),
    radial-gradient(circle at 10% 90%, rgba(80,130,255,.35), transparent 45%),
    linear-gradient(150deg, var(--sc-navy) 0%, var(--sc-navy-2) 55%, #1d3f8f 100%);
}
.sc-auth-brand::after {
  content: ''; position: absolute; inset: 0; pointer-events: none; opacity: .5;
  background-image:
    linear-gradient(rgba(255,255,255,.05) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255,255,255,.05) 1px, transparent 1px);
  background-size: 44px 44px;
  mask-image: linear-gradient(180deg, transparent, #000 30%, #000 70%, transparent);
}
.sc-auth-brand > * { position: relative; z-index: 1; }
.sc-auth-logo { display: flex; align-items: center; gap: .75rem; font-weight: 700; font-size: 1.25rem; letter-spacing: -.01em; }
.sc-auth-logo-mark {
  width: 44px; height: 44px; border-radius: 12px; display: grid; place-items: center;
  background: linear-gradient(135deg, var(--sc-gold), #ffd772); color: var(--sc-navy);
  box-shadow: 0 8px 24px rgba(245,184,46,.35);
}
.sc-auth-logo small { display: block; font-size: .72rem; font-weight: 500; opacity: .7; letter-spacing: .04em; text-transform: uppercase; }
.sc-auth-hero h1 { font-size: clamp(1.9rem, 3.2vw, 2.75rem); line-height: 1.15; margin: 0 0 1rem; font-weight: 800; letter-spacing: -.02em; }
.sc-auth-hero h1 span { color: var(--sc-gold); }
.sc-auth-hero p { margin: 0; max-width: 30rem; color: rgba(255,255,255,.78); font-size: 1.02rem; }
.sc-auth-features { list-style: none; margin: 2rem 0 0; padding: 0; display: grid; gap: .9rem; }
.sc-auth-features li { display: flex; gap: .85rem; align-items: flex-start; color: rgba(255,255,255,.9); font-size: .95rem; }
.sc-auth-features svg { flex: none; margin-top: 1px; padding: 6px; width: 30px; height: 30px; border-radius: 9px; background: rgba(255,255,255,.1); color: var(--sc-gold); }
.sc-auth-features strong { display: block; color: #fff; font-weight: 600; }
.sc-auth-brand-foot { font-size: .8rem; color: rgba(255,255,255,.55); }

/* ── Panneau formulaire ────────────────────────────────────────────────── */
.sc-auth-main { display: flex; align-items: center; justify-content: center; padding: clamp(1.5rem, 4vw, 3rem) clamp(1rem, 4vw, 3rem); min-height: 100vh; }
.sc-auth-card {
  width: 100%; max-width: 440px; background: #fff; border: 1px solid #e6ebf3; border-radius: 20px;
  padding: clamp(1.5rem, 4vw, 2.5rem);
  box-shadow: 0 1px 2px rgba(15,23,42,.04), 0 18px 48px -12px rgba(15,23,42,.12);
  animation: sc-auth-in .45s ease both;
}
.sc-auth-card.sc-wide { max-width: 540px; }
@keyframes sc-auth-in { from { opacity: 0; transform: translateY(10px); } to { opacity: 1; transform: none; } }
.sc-auth-card h2 { margin: 0; font-size: 1.6rem; font-weight: 750; letter-spacing: -.02em; color: var(--sc-text); }
.sc-auth-sub { margin: .35rem 0 1.6rem; color: var(--sc-muted); font-size: .95rem; }

.sc-auth-alert { display: flex; gap: .6rem; align-items: flex-start; padding: .8rem .95rem; border-radius: 12px; font-size: .9rem; margin-bottom: 1.25rem; border: 1px solid; }
.sc-auth-alert svg { flex: none; margin-top: 2px; }
.sc-auth-alert.sc-error { background: var(--sc-danger-bg); border-color: #fecaca; color: #991b1b; }
.sc-auth-alert.sc-info { background: #eff6ff; border-color: #bfdbfe; color: #1e40af; }

.sc-auth-form { display: grid; gap: 1.05rem; }
.sc-auth-row { display: grid; grid-template-columns: 1fr 1fr; gap: 1rem; }
.sc-auth-field { display: grid; gap: .4rem; }
.sc-auth-label { display: flex; justify-content: space-between; align-items: baseline; font-size: .86rem; font-weight: 600; color: #1e293b; }
.sc-auth-label .sc-opt { font-weight: 400; color: var(--sc-muted); font-size: .78rem; }
.sc-auth-control { position: relative; }
.sc-auth-control > svg.sc-icon { position: absolute; left: .85rem; top: 50%; transform: translateY(-50%); color: #94a3b8; pointer-events: none; transition: color .15s; }
.sc-auth input.sc-auth-input, .sc-auth select.sc-auth-input {
  width: 100%; height: 46px; padding: 0 .9rem 0 2.6rem; font: inherit; font-size: .95rem; color: var(--sc-text);
  background: #fff; border: 1.5px solid var(--sc-border); border-radius: 12px; outline: none;
  transition: border-color .15s, box-shadow .15s, background .15s; appearance: none;
}
.sc-auth select.sc-auth-input { padding-right: 2.4rem; cursor: pointer;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='16' height='16' fill='none' stroke='%2364748b' stroke-width='2' viewBox='0 0 24 24'%3E%3Cpath d='m6 9 6 6 6-6'/%3E%3C/svg%3E");
  background-repeat: no-repeat; background-position: right .85rem center; }
.sc-auth input.sc-auth-input.sc-has-toggle { padding-right: 3rem; }
.sc-auth input.sc-auth-input::placeholder { color: #a3afc2; }
.sc-auth .sc-auth-input:hover { border-color: #c3cde0; }
.sc-auth .sc-auth-input:focus { border-color: var(--sc-primary); box-shadow: 0 0 0 4px var(--sc-primary-ring); }
.sc-auth-control:focus-within > svg.sc-icon { color: var(--sc-primary); }
.sc-auth .sc-auth-input[aria-invalid="true"] { border-color: var(--sc-danger); background: #fffafa; }
.sc-auth .sc-auth-input[aria-invalid="true"]:focus { box-shadow: 0 0 0 4px rgba(220,38,38,.15); }
.sc-auth-field-error { display: flex; gap: .35rem; align-items: center; color: var(--sc-danger); font-size: .8rem; }
.sc-auth-hint { color: var(--sc-muted); font-size: .8rem; }

.sc-auth button.sc-auth-toggle {
  position: absolute; right: .35rem; top: 50%; transform: translateY(-50%);
  width: 38px; height: 38px; padding: 0; border: 0; border-radius: 9px; background: transparent;
  color: #64748b; display: grid; place-items: center; cursor: pointer;
}
.sc-auth button.sc-auth-toggle:hover { background: #f1f5f9; color: var(--sc-text); }
.sc-auth button.sc-auth-toggle:focus-visible { outline: 2px solid var(--sc-primary); outline-offset: 1px; }

.sc-auth button.sc-auth-submit {
  position: relative; height: 48px; margin-top: .35rem; border: 0; border-radius: 12px; padding: 0 1.2rem;
  font: inherit; font-weight: 650; font-size: .98rem; color: #fff; cursor: pointer;
  background: linear-gradient(180deg, #2a5ff0, var(--sc-primary));
  box-shadow: 0 1px 0 rgba(255,255,255,.15) inset, 0 8px 20px -6px rgba(33,82,217,.55);
  display: inline-flex; align-items: center; justify-content: center; gap: .6rem;
  transition: transform .12s, box-shadow .15s, filter .15s;
}
.sc-auth button.sc-auth-submit:hover:not(:disabled) { filter: brightness(1.06); box-shadow: 0 1px 0 rgba(255,255,255,.15) inset, 0 12px 26px -8px rgba(33,82,217,.6); }
.sc-auth button.sc-auth-submit:active:not(:disabled) { transform: translateY(1px); }
.sc-auth button.sc-auth-submit:focus-visible { outline: 3px solid var(--sc-primary-ring); outline-offset: 2px; }
.sc-auth button.sc-auth-submit:disabled { cursor: not-allowed; opacity: .75; }
.sc-auth-spinner { width: 18px; height: 18px; border-radius: 50%; border: 2.5px solid rgba(255,255,255,.35); border-top-color: #fff; animation: sc-spin .7s linear infinite; }
@keyframes sc-spin { to { transform: rotate(360deg); } }

.sc-auth-footer { margin: 1.5rem 0 0; text-align: center; color: var(--sc-muted); font-size: .92rem; }
.sc-auth a.sc-auth-link { color: var(--sc-primary); font-weight: 600; text-decoration: none; }
.sc-auth a.sc-auth-link:hover { text-decoration: underline; color: var(--sc-primary-hover); }
.sc-auth-divider { height: 1px; background: #eef2f7; margin: 1.5rem 0 0; }

/* Choix du rôle */
.sc-auth-roles { display: grid; grid-template-columns: 1fr 1fr; gap: .75rem; border: 0; padding: 0; margin: 0; min-width: 0; }
.sc-auth-roles legend { padding: 0; margin-bottom: .4rem; font-size: .86rem; font-weight: 600; color: #1e293b; }
.sc-auth-role { position: relative; display: flex; gap: .7rem; align-items: center; padding: .8rem .9rem; border: 1.5px solid var(--sc-border); border-radius: 12px; cursor: pointer; transition: border-color .15s, background .15s, box-shadow .15s; }
.sc-auth-role:hover { border-color: #c3cde0; }
.sc-auth-role input { position: absolute; opacity: 0; pointer-events: none; }
.sc-auth-role svg { flex: none; width: 36px; height: 36px; padding: 8px; border-radius: 10px; background: #f1f5f9; color: #475569; transition: background .15s, color .15s; }
.sc-auth-role strong { display: block; font-size: .9rem; color: var(--sc-text); }
.sc-auth-role span { display: block; font-size: .76rem; color: var(--sc-muted); }
.sc-auth-role.sc-checked { border-color: var(--sc-primary); background: #f5f8ff; box-shadow: 0 0 0 3px var(--sc-primary-ring); }
.sc-auth-role.sc-checked svg { background: var(--sc-primary); color: #fff; }
.sc-auth-role:has(input:focus-visible) { outline: 2px solid var(--sc-primary); outline-offset: 2px; }

/* Robustesse du mot de passe */
.sc-auth-strength { display: grid; gap: .45rem; }
.sc-auth-meter { display: grid; grid-template-columns: repeat(4, 1fr); gap: 4px; }
.sc-auth-meter i { height: 4px; border-radius: 4px; background: #e2e8f0; transition: background .2s; }
.sc-auth-rules { list-style: none; margin: 0; padding: 0; display: flex; flex-wrap: wrap; gap: .3rem .9rem; font-size: .78rem; color: var(--sc-muted); }
.sc-auth-rules li { display: inline-flex; align-items: center; gap: .3rem; }
.sc-auth-rules li.sc-ok { color: var(--sc-success); }

/* ── Responsive ────────────────────────────────────────────────────────── */
@media (max-width: 960px) {
  .sc-auth { grid-template-columns: 1fr; }
  .sc-auth-brand { position: relative; min-height: auto; padding: 1.5rem clamp(1rem, 5vw, 2.5rem) 1.75rem; gap: 1.25rem; }
  .sc-auth-features, .sc-auth-brand-foot { display: none; }
  .sc-auth-hero h1 { font-size: 1.6rem; margin-bottom: .4rem; }
  .sc-auth-hero p { font-size: .92rem; }
  .sc-auth-main { min-height: auto; align-items: flex-start; padding-top: 0; }
  .sc-auth-card { margin-top: -1rem; }
}
@media (max-width: 520px) {
  .sc-auth-hero p { display: none; }
  .sc-auth-row, .sc-auth-roles { grid-template-columns: 1fr; }
  .sc-auth-card { border-radius: 16px; }
  .sc-auth-main { padding-left: .75rem; padding-right: .75rem; }
}
@media (prefers-reduced-motion: reduce) {
  .sc-auth-card, .sc-auth-spinner { animation: none; }
}
`

/* ── Icônes (SVG inline, sans dépendance) ─────────────────────────────── */
const svgProps = { width: 18, height: 18, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor',
  strokeWidth: 2, strokeLinecap: 'round', strokeLinejoin: 'round', 'aria-hidden': true }

export const Icon = {
  Cap: (p) => (<svg {...svgProps} {...p}><path d="M22 10 12 5 2 10l10 5 10-5Z"/><path d="M6 12v5c3 2 9 2 12 0v-5"/></svg>),
  Mail: (p) => (<svg {...svgProps} {...p}><rect x="2" y="4" width="20" height="16" rx="2"/><path d="m22 7-10 6L2 7"/></svg>),
  Lock: (p) => (<svg {...svgProps} {...p}><rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/></svg>),
  User: (p) => (<svg {...svgProps} {...p}><circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/></svg>),
  Id: (p) => (<svg {...svgProps} {...p}><rect x="2" y="5" width="20" height="14" rx="2"/><circle cx="8" cy="12" r="2"/><path d="M14 10h4M14 14h4"/></svg>),
  Building: (p) => (<svg {...svgProps} {...p}><path d="M3 21h18M5 21V7l7-4 7 4v14M9 21v-6h6v6M9 10h.01M15 10h.01"/></svg>),
  Eye: (p) => (<svg {...svgProps} {...p}><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12Z"/><circle cx="12" cy="12" r="3"/></svg>),
  EyeOff: (p) => (<svg {...svgProps} {...p}><path d="M17.94 17.94A10.07 10.07 0 0 1 12 19c-6.5 0-10-7-10-7a18.5 18.5 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c6.5 0 10 7 10 7a18.5 18.5 0 0 1-2.16 3.19M14.12 14.12a3 3 0 1 1-4.24-4.24M1 1l22 22"/></svg>),
  Alert: (p) => (<svg {...svgProps} {...p}><circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/></svg>),
  Info: (p) => (<svg {...svgProps} {...p}><circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/></svg>),
  Check: (p) => (<svg {...svgProps} {...p}><path d="M20 6 9 17l-5-5"/></svg>),
  Calendar: (p) => (<svg {...svgProps} {...p}><rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/></svg>),
  Shield: (p) => (<svg {...svgProps} {...p}><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z"/><path d="m9 12 2 2 4-4"/></svg>),
  Bell: (p) => (<svg {...svgProps} {...p}><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9M10.3 21a1.94 1.94 0 0 0 3.4 0"/></svg>),
  Teacher: (p) => (<svg {...svgProps} {...p}><rect x="3" y="3" width="18" height="12" rx="2"/><path d="M7 21l3-6M17 21l-3-6M8 8h8M8 11h5"/></svg>),
}

/* ── Composants partagés ──────────────────────────────────────────────── */
export function AuthLayout({ children }) {
  return (
    <div className="sc-auth">
      <style>{authStyles}</style>

      <aside className="sc-auth-brand">
        <div className="sc-auth-logo">
          <span className="sc-auth-logo-mark"><Icon.Cap width={24} height={24} /></span>
          <span>SmartCampus<small>ENSA Khouribga</small></span>
        </div>

        <div className="sc-auth-hero">
          <h1>Votre campus, <span>connecté</span>.</h1>
          <p>Réservez salles, laboratoires et équipements, suivez vos demandes
            et gérez votre vie de campus depuis une seule plateforme.</p>
          <ul className="sc-auth-features">
            <li><Icon.Calendar /><div><strong>Réservations en temps réel</strong>Disponibilités des espaces mises à jour instantanément.</div></li>
            <li><Icon.Bell /><div><strong>Notifications</strong>Confirmations et rappels pour chaque réservation.</div></li>
            <li><Icon.Shield /><div><strong>Accès sécurisé</strong>Authentification protégée et droits selon votre profil.</div></li>
          </ul>
        </div>

        <p className="sc-auth-brand-foot">© {new Date().getFullYear()} SmartCampus · École Nationale des Sciences Appliquées</p>
      </aside>

      <main className="sc-auth-main">{children}</main>
    </div>
  )
}

export function FormAlert({ type = 'error', children }) {
  if (!children) return null
  const AlertIcon = type === 'error' ? Icon.Alert : Icon.Info
  return (
    <div className={`sc-auth-alert sc-${type}`} role={type === 'error' ? 'alert' : 'status'}>
      <AlertIcon />
      <div>{children}</div>
    </div>
  )
}

export function FieldError({ id, message }) {
  if (!message) return null
  return (
    <span id={id} className="sc-auth-field-error">
      <Icon.Alert width={14} height={14} />{message}
    </span>
  )
}

export function PasswordInput({ id, value, onChange, onBlur, invalid, describedBy,
                               autoComplete = 'current-password', placeholder = '••••••••', inputRef }) {
  const [visible, setVisible] = useState(false)
  return (
    <div className="sc-auth-control">
      <Icon.Lock className="sc-icon" />
      <input
        ref={inputRef} id={id} name={id} className="sc-auth-input sc-has-toggle"
        type={visible ? 'text' : 'password'} value={value} onChange={onChange} onBlur={onBlur}
        autoComplete={autoComplete} placeholder={placeholder} maxLength={72}
        aria-invalid={invalid || undefined} aria-describedby={describedBy}
      />
      <button type="button" className="sc-auth-toggle" onClick={() => setVisible((v) => !v)}
        aria-label={visible ? 'Masquer le mot de passe' : 'Afficher le mot de passe'} aria-pressed={visible}>
        {visible ? <Icon.EyeOff /> : <Icon.Eye />}
      </button>
    </div>
  )
}

export function SubmitButton({ loading, children, loadingText }) {
  return (
    <button type="submit" className="sc-auth-submit" disabled={loading} aria-busy={loading}>
      {loading && <span className="sc-auth-spinner" aria-hidden="true" />}
      {loading ? loadingText : children}
    </button>
  )
}

/* ── Validation ───────────────────────────────────────────────────────── */
function validateLogin({ email, password }) {
  const errors = {}
  if (!email.trim()) errors.email = 'L\'email est obligatoire.'
  else if (!EMAIL_RE.test(email.trim())) errors.email = 'Format d\'email invalide.'
  if (!password) errors.password = 'Le mot de passe est obligatoire.'
  return errors
}

/* ══════════════════════════════════════════════════════════════════════════
   Page de connexion
   ══════════════════════════════════════════════════════════════════════════ */
export default function LoginPage() {
  const { login, user, loading: sessionLoading, sessionExpired } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const from = location.state?.from?.pathname || '/'

  const [form, setForm] = useState({ email: location.state?.email || '', password: '' })
  const [touched, setTouched] = useState({})
  const [serverError, setServerError] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const emailRef = useRef(null)
  const passwordRef = useRef(null)

  useEffect(() => { document.title = 'Connexion · SmartCampus' }, [])

  const errors = validateLogin(form)
  const showError = (field) => (touched[field] ? errors[field] : undefined)

  const update = (field) => (e) => {
    setForm((f) => ({ ...f, [field]: e.target.value }))
    if (serverError) setServerError('')
  }
  const blur = (field) => () => setTouched((t) => ({ ...t, [field]: true }))

  const handleSubmit = async (e) => {
    e.preventDefault()
    setTouched({ email: true, password: true })
    if (Object.keys(errors).length) {
      (errors.email ? emailRef : passwordRef).current?.focus()
      return
    }
    setSubmitting(true)
    setServerError('')
    try {
      await login(form.email, form.password)
      navigate(from, { replace: true })
    } catch (err) {
      setServerError(err.displayMessage || 'Connexion impossible.')
      setForm((f) => ({ ...f, password: '' }))
      setTouched((t) => ({ ...t, password: false }))
      passwordRef.current?.focus()
    } finally {
      setSubmitting(false)
    }
  }

  // Déjà connecté : inutile d'afficher le formulaire.
  if (!sessionLoading && user && !submitting) return <Navigate to={from} replace />

  return (
    <AuthLayout>
      <div className="sc-auth-card">
        <h2>Bon retour</h2>
        <p className="sc-auth-sub">Connectez-vous pour accéder à votre espace SmartCampus.</p>

        {sessionExpired && !serverError && (
          <FormAlert type="info">Votre session a expiré. Veuillez vous reconnecter.</FormAlert>
        )}
        {location.state?.registered && !serverError && (
          <FormAlert type="info">Compte créé avec succès. Vous pouvez vous connecter.</FormAlert>
        )}
        <FormAlert>{serverError}</FormAlert>

        <form className="sc-auth-form" onSubmit={handleSubmit} noValidate>
          <div className="sc-auth-field">
            <label className="sc-auth-label" htmlFor="email">Adresse email</label>
            <div className="sc-auth-control">
              <Icon.Mail className="sc-icon" />
              <input
                ref={emailRef} id="email" name="email" type="email" inputMode="email"
                className="sc-auth-input" placeholder="prenom.nom@ensa.ac.ma"
                autoComplete="username" autoFocus maxLength={200}
                value={form.email} onChange={update('email')} onBlur={blur('email')}
                aria-invalid={!!showError('email') || undefined}
                aria-describedby={showError('email') ? 'email-error' : undefined}
              />
            </div>
            <FieldError id="email-error" message={showError('email')} />
          </div>

          <div className="sc-auth-field">
            <label className="sc-auth-label" htmlFor="password">Mot de passe</label>
            <PasswordInput
              id="password" inputRef={passwordRef}
              value={form.password} onChange={update('password')} onBlur={blur('password')}
              invalid={!!showError('password')}
              describedBy={showError('password') ? 'password-error' : undefined}
            />
            <FieldError id="password-error" message={showError('password')} />
          </div>

          <SubmitButton loading={submitting} loadingText="Connexion en cours…">Se connecter</SubmitButton>
        </form>

        <div className="sc-auth-divider" />
        <p className="sc-auth-footer">
          Pas encore de compte ? <Link className="sc-auth-link" to="/register" state={{ from: location.state?.from }}>Créer un compte</Link>
        </p>
      </div>
    </AuthLayout>
  )
}
