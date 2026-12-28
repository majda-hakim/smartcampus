/* eslint-disable react/prop-types, react-refresh/only-export-components --
   Pas de paquet prop-types ; ce module partage la mise en page des pages P4
   (Accueil, Tableau de bord, Administration) et quelques éléments d'interface. */
/**
 * Mise en page commune des pages Accueil / Tableau de bord / Administration :
 * conteneur .sc-shell (styles et thème isolés, voir index.css), en-tête global,
 * bandeau et contenu. Fournit aussi icônes, fenêtres modales et squelettes.
 */
import { useEffect, useRef } from 'react'
import Header from './Header'

const svgProps = { width: 18, height: 18, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor',
  strokeWidth: 2, strokeLinecap: 'round', strokeLinejoin: 'round', 'aria-hidden': true }

export const Icon = {
  Calendar: (p) => <svg {...svgProps} {...p}><rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/></svg>,
  Clock: (p) => <svg {...svgProps} {...p}><circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/></svg>,
  Check: (p) => <svg {...svgProps} {...p}><path d="M20 6 9 17l-5-5"/></svg>,
  X: (p) => <svg {...svgProps} {...p}><path d="M18 6 6 18M6 6l12 12"/></svg>,
  Building: (p) => <svg {...svgProps} {...p}><rect x="4" y="2" width="16" height="20" rx="2"/><path d="M9 22v-4h6v4M8 6h.01M16 6h.01M12 6h.01M12 10h.01M12 14h.01M16 10h.01M16 14h.01M8 10h.01M8 14h.01"/></svg>,
  Users: (p) => <svg {...svgProps} {...p}><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75"/></svg>,
  Trend: (p) => <svg {...svgProps} {...p}><path d="m22 7-8.5 8.5-5-5L2 17"/><path d="M16 7h6v6"/></svg>,
  Alert: (p) => <svg {...svgProps} {...p}><circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/></svg>,
  Plus: (p) => <svg {...svgProps} {...p}><path d="M12 5v14M5 12h14"/></svg>,
  Edit: (p) => <svg {...svgProps} {...p}><path d="M12 20h9M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1 1-4Z"/></svg>,
  Power: (p) => <svg {...svgProps} {...p}><path d="M18.36 6.64a9 9 0 1 1-12.73 0M12 2v10"/></svg>,
  Restore: (p) => <svg {...svgProps} {...p}><path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/></svg>,
  Refresh: (p) => <svg {...svgProps} {...p}><path d="M21 12a9 9 0 1 1-3-6.7L21 8"/><path d="M21 3v5h-5"/></svg>,
  Search: (p) => <svg {...svgProps} {...p}><circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/></svg>,
  Arrow: (p) => <svg {...svgProps} {...p}><path d="M5 12h14M12 5l7 7-7 7"/></svg>,
  Shield: (p) => <svg {...svgProps} {...p}><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z"/></svg>,
  Pin: (p) => <svg {...svgProps} {...p}><path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z"/><circle cx="12" cy="10" r="3"/></svg>,
  Trash: (p) => <svg {...svgProps} {...p}><path d="M3 6h18M8 6V4h8v2m3 0-1 14H6L5 6m4 4v6m6-6v6"/></svg>,
  Download: (p) => <svg {...svgProps} {...p}><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4M7 10l5 5 5-5M12 15V3"/></svg>,
}

/** Statuts renvoyés par l'API Réservations (minuscules) -> libellé et classe. */
export const STATUS = {
  pending:   { label: 'En attente', cls: 'sh-badge-warning' },
  confirmed: { label: 'Confirmée', cls: 'sh-badge-success' },
  rejected:  { label: 'Refusée', cls: 'sh-badge-danger' },
  cancelled: { label: 'Annulée', cls: 'sh-badge-neutral' },
}

export function StatusBadge({ status }) {
  const info = STATUS[status] || { label: status, cls: 'sh-badge-neutral' }
  return <span className={`sh-badge ${info.cls}`}>{info.label}</span>
}

export default function PageShell({ title, subtitle, actions, children }) {
  return (
    <div className="sc-shell">
      <Header />
      {title && (
        <section className="sh-hero">
          <div className="sh-hero-in">
            <div>
              <h1>{title}</h1>
              {subtitle && <p>{subtitle}</p>}
            </div>
            {actions && <div className="sh-hero-actions">{actions}</div>}
          </div>
        </section>
      )}
      <main className={title ? 'sh-main' : 'sh-main sh-main-flat'}>{children}</main>
    </div>
  )
}

/** Fenêtre modale : Échap ou clic sur le fond pour fermer, focus sur le premier champ. */
export function Modal({ title, onClose, footer, children, wide = false }) {
  const ref = useRef(null)
  const onCloseRef = useRef(onClose)
  useEffect(() => { onCloseRef.current = onClose })

  useEffect(() => {
    const onKey = (e) => { if (e.key === 'Escape') onCloseRef.current() }
    document.addEventListener('keydown', onKey)
    const previous = document.activeElement
    const first = ref.current?.querySelector('input, textarea, select, button')
    ;(first || ref.current)?.focus()
    return () => {
      document.removeEventListener('keydown', onKey)
      previous?.focus?.()
    }
  }, [])

  return (
    <div className="sh-modal-back" onMouseDown={(e) => { if (e.target === e.currentTarget) onCloseRef.current() }}>
      <div ref={ref} className={`sh-modal${wide ? ' sh-modal-wide' : ''}`} role="dialog" aria-modal="true"
        aria-labelledby="sh-modal-title" tabIndex={-1}>
        <div className="sh-modal-head">
          <h2 id="sh-modal-title">{title}</h2>
          <button type="button" className="sh-icon-btn sh-icon-btn-plain" onClick={() => onCloseRef.current()} aria-label="Fermer">
            <Icon.X />
          </button>
        </div>
        <div className="sh-modal-body">{children}</div>
        {footer && <div className="sh-modal-foot">{footer}</div>}
      </div>
    </div>
  )
}

/** Carte indicateur (KPI) : icône, libellé, valeur et précision facultative. */
export function Kpi({ icon, label, value, hint, tone = 'primary' }) {
  return (
    <div className={`sh-kpi sh-tone-${tone}`}>
      <span className="sh-kpi-ico">{icon}</span>
      <div>
        <span className="sh-kpi-label">{label}</span>
        <strong className="sh-kpi-value">{value}</strong>
        {hint && <span className="sh-kpi-hint">{hint}</span>}
      </div>
    </div>
  )
}

export function Spinner() {
  return <span className="sh-spin" aria-hidden="true" />
}

export function SkeletonRows({ rows = 4 }) {
  return (
    <div className="sh-skel-list" aria-busy="true" aria-label="Chargement">
      {Array.from({ length: rows }, (_, i) => <div key={i} className="sh-skel sh-skel-row" />)}
    </div>
  )
}

export function EmptyState({ icon, title, children }) {
  return (
    <div className="sh-empty">
      {icon && <span className="sh-empty-ico">{icon}</span>}
      <strong>{title}</strong>
      {children && <p>{children}</p>}
    </div>
  )
}

/** Formatage des dates/heures renvoyées par l'API (date ISO, heures HH:mm). */
export function formatDate(iso, opts = { weekday: 'short', day: 'numeric', month: 'short' }) {
  if (!iso) return '—'
  const d = new Date(`${iso}T00:00:00`)
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleDateString('fr-FR', opts)
}

export function hoursBetween(start, end) {
  if (!start || !end) return 0
  const [sh, sm] = start.split(':').map(Number)
  const [eh, em] = end.split(':').map(Number)
  return Math.max(0, (eh * 60 + em - sh * 60 - sm) / 60)
}
