/* eslint-disable react/prop-types, react-refresh/only-export-components --
   Pas de paquet prop-types dans le projet ; FACILITY_TYPES est partagé avec FacilitiesPage. */
import { useEffect } from 'react'

/* ── Types de salles (valeurs de l'API -> libellé, couleur, icône) ─────── */
export const FACILITY_TYPES = {
  room:       { label: 'Salle de cours', color: '#2152d9', bg: '#eef3ff' },
  lab:        { label: 'Laboratoire',    color: '#7c3aed', bg: '#f4efff' },
  auditorium: { label: 'Amphithéâtre',   color: '#0f766e', bg: '#e8f8f5' },
  study_room: { label: 'Salle d\'étude', color: '#b45309', bg: '#fff6e5' },
  sports:     { label: 'Terrain sportif', color: '#be123c', bg: '#fff0f3' },
  gym:        { label: 'Salle de sport', color: '#c2410c', bg: '#fff3eb' },
  other:      { label: 'Autre',          color: '#475569', bg: '#f1f5f9' },
}

export const typeInfo = (type) => FACILITY_TYPES[type] || FACILITY_TYPES.other

const svgProps = { width: 18, height: 18, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor',
  strokeWidth: 2, strokeLinecap: 'round', strokeLinejoin: 'round', 'aria-hidden': true }

export const TypeIcon = ({ type, ...p }) => {
  switch (type) {
    case 'lab':
      return <svg {...svgProps} {...p}><path d="M9 3h6M10 3v6L4.5 19a1.5 1.5 0 0 0 1.3 2h12.4a1.5 1.5 0 0 0 1.3-2L14 9V3"/><path d="M7 15h10"/></svg>
    case 'auditorium':
      return <svg {...svgProps} {...p}><path d="M3 21h18M5 21v-4l7-3 7 3v4"/><path d="M9 21v-3h6v3M12 3v7M8 6l4-3 4 3"/></svg>
    case 'study_room':
      return <svg {...svgProps} {...p}><path d="M2 4h7a3 3 0 0 1 3 3v14a2 2 0 0 0-2-2H2zM22 4h-7a3 3 0 0 0-3 3v14a2 2 0 0 1 2-2h8z"/></svg>
    case 'sports':
      return <svg {...svgProps} {...p}><circle cx="12" cy="12" r="10"/><path d="M12 2a15 15 0 0 1 0 20M12 2a15 15 0 0 0 0 20M2 12h20"/></svg>
    case 'gym':
      return <svg {...svgProps} {...p}><path d="M6 7v10M18 7v10M3 10v4M21 10v4M6 12h12"/></svg>
    case 'other':
      return <svg {...svgProps} {...p}><rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/></svg>
    default:
      return <svg {...svgProps} {...p}><rect x="3" y="4" width="18" height="12" rx="2"/><path d="M8 20h8M12 16v4"/></svg>
  }
}

const Ico = {
  Pin: (p) => <svg {...svgProps} {...p}><path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z"/><circle cx="12" cy="10" r="3"/></svg>,
  Users: (p) => <svg {...svgProps} {...p}><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75"/></svg>,
  Shield: (p) => <svg {...svgProps} {...p}><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z"/></svg>,
  Calendar: (p) => <svg {...svgProps} {...p}><rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/></svg>,
  Edit: (p) => <svg {...svgProps} {...p}><path d="M12 20h9M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1 1-4Z"/></svg>,
  Power: (p) => <svg {...svgProps} {...p}><path d="M18.36 6.64a9 9 0 1 1-12.73 0M12 2v10"/></svg>,
  Restore: (p) => <svg {...svgProps} {...p}><path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/></svg>,
}

const STYLE_ID = 'sc-facility-card-styles'
const css = `
.sc-fcard {
  position: relative; display: flex; flex-direction: column; min-width: 0; overflow: hidden;
  background: #fff; border: 1px solid #e6ebf3; border-radius: 18px; color: #0f172a; text-align: left;
  font-family: Inter, system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif;
  box-shadow: 0 1px 2px rgba(15,23,42,.04), 0 8px 24px -14px rgba(15,23,42,.18);
  transition: transform .18s ease, box-shadow .18s ease, border-color .18s;
}
.sc-fcard:hover { transform: translateY(-3px); border-color: #d4dcea; box-shadow: 0 2px 4px rgba(15,23,42,.05), 0 20px 40px -18px rgba(15,23,42,.28); }
.sc-fcard.sc-inactive { opacity: .72; }
.sc-fcard.sc-inactive:hover { transform: none; }
.sc-fcard-media { position: relative; height: 128px; display: grid; place-items: center; overflow: hidden; }
.sc-fcard-media img { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; }
.sc-fcard-media::after { content: ''; position: absolute; inset: 0; background: linear-gradient(180deg, transparent 45%, rgba(11,31,75,.35)); pointer-events: none; }
.sc-fcard-media .sc-fcard-glyph { width: 56px; height: 56px; padding: 14px; border-radius: 16px; background: rgba(255,255,255,.85); box-shadow: 0 8px 24px -8px rgba(15,23,42,.25); }
.sc-fcard-badges { position: absolute; top: .75rem; left: .75rem; right: .75rem; display: flex; justify-content: space-between; gap: .5rem; z-index: 1; }
.sc-fcard-badge { display: inline-flex; align-items: center; gap: .35rem; padding: .25rem .6rem; border-radius: 999px; font-size: .72rem; font-weight: 650; background: rgba(255,255,255,.94); box-shadow: 0 2px 8px rgba(15,23,42,.08); white-space: nowrap; }
.sc-fcard-badge.sc-off { background: #0f172a; color: #fff; }
.sc-fcard-body { display: flex; flex-direction: column; gap: .7rem; padding: 1rem 1.1rem 1.1rem; flex: 1; }
.sc-fcard-title { margin: 0; font-size: 1.06rem; font-weight: 700; letter-spacing: -.01em; line-height: 1.3; color: #0f172a; overflow-wrap: anywhere; }
.sc-fcard-meta { display: flex; flex-wrap: wrap; gap: .4rem 1rem; color: #64748b; font-size: .84rem; }
.sc-fcard-meta span { display: inline-flex; align-items: center; gap: .35rem; }
.sc-fcard-meta svg { width: 15px; height: 15px; color: #94a3b8; }
.sc-fcard-desc { margin: 0; color: #475569; font-size: .86rem; line-height: 1.5; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.sc-fcard-tags { display: flex; flex-wrap: wrap; gap: .35rem; }
.sc-fcard-tag { padding: .2rem .55rem; border-radius: 8px; background: #f1f5f9; color: #334155; font-size: .74rem; font-weight: 500; }
.sc-fcard-tag.sc-warn { background: #fff7e6; color: #b45309; display: inline-flex; gap: .3rem; align-items: center; }
.sc-fcard-tag.sc-warn svg { width: 12px; height: 12px; }
.sc-fcard-actions { display: flex; gap: .5rem; margin-top: auto; padding-top: .35rem; }
.sc-fcard button.sc-fcard-btn {
  display: inline-flex; align-items: center; justify-content: center; gap: .45rem; height: 40px; padding: 0 .95rem;
  border-radius: 11px; border: 1.5px solid transparent; font: inherit; font-size: .88rem; font-weight: 600; cursor: pointer;
  transition: background .15s, border-color .15s, color .15s, filter .15s;
}
.sc-fcard button.sc-fcard-btn svg { width: 16px; height: 16px; }
.sc-fcard button.sc-primary { flex: 1; color: #fff; background: linear-gradient(180deg, #2a5ff0, #2152d9); box-shadow: 0 6px 16px -8px rgba(33,82,217,.7); }
.sc-fcard button.sc-primary:hover:not(:disabled) { filter: brightness(1.07); }
.sc-fcard button.sc-icon { width: 40px; padding: 0; color: #475569; background: #fff; border-color: #dbe2ee; }
.sc-fcard button.sc-icon:hover { background: #f8fafc; border-color: #c3cde0; color: #0f172a; }
.sc-fcard button.sc-icon.sc-danger:hover { color: #dc2626; border-color: #fecaca; background: #fef2f2; }
.sc-fcard button.sc-icon.sc-success:hover { color: #16a34a; border-color: #bbf7d0; background: #f0fdf4; }
.sc-fcard button.sc-fcard-btn:focus-visible { outline: 3px solid rgba(33,82,217,.3); outline-offset: 2px; }
.sc-fcard button.sc-fcard-btn:disabled { opacity: .55; cursor: not-allowed; }
@media (prefers-reduced-motion: reduce) { .sc-fcard, .sc-fcard:hover { transition: none; transform: none; } }
`

function useCardStyles() {
  useEffect(() => {
    if (document.getElementById(STYLE_ID)) return
    const el = document.createElement('style')
    el.id = STYLE_ID
    el.textContent = css
    document.head.appendChild(el)
  }, [])
}

/**
 * Carte d'une salle.
 * @param facility        objet renvoyé par l'API (snake_case)
 * @param onView          ouvre le détail / les disponibilités
 * @param isAdmin         affiche les actions d'administration
 * @param onEdit          (admin) modifier la salle
 * @param onToggleActive  (admin) désactiver / réactiver la salle
 */
export default function FacilityCard({ facility, onView, isAdmin = false, onEdit, onToggleActive, busy = false }) {
  useCardStyles()

  const {
    name, location, capacity, description, amenities = [],
    facility_type: type, image_url: imageUrl, requires_approval: requiresApproval, is_active: isActive,
  } = facility
  const info = typeInfo(type)
  const visibleTags = amenities.slice(0, 3)
  const extraTags = amenities.length - visibleTags.length

  return (
    <article className={`sc-fcard${isActive ? '' : ' sc-inactive'}`} aria-label={name}>
      <div className="sc-fcard-media"
        style={{ background: `linear-gradient(135deg, ${info.bg}, #ffffff 70%), ${info.bg}` }}>
        {imageUrl
          ? <img src={imageUrl} alt="" loading="lazy" onError={(e) => { e.currentTarget.style.display = 'none' }} />
          : <TypeIcon type={type} className="sc-fcard-glyph" style={{ color: info.color }} />}
        <div className="sc-fcard-badges">
          <span className="sc-fcard-badge" style={{ color: info.color }}>
            <TypeIcon type={type} width={13} height={13} />{info.label}
          </span>
          {!isActive && <span className="sc-fcard-badge sc-off">Désactivée</span>}
        </div>
      </div>

      <div className="sc-fcard-body">
        <h3 className="sc-fcard-title">{name}</h3>
        <div className="sc-fcard-meta">
          <span><Ico.Pin />{location}</span>
          <span><Ico.Users />{capacity} {capacity > 1 ? 'places' : 'place'}</span>
        </div>

        {description && <p className="sc-fcard-desc">{description}</p>}

        {(visibleTags.length > 0 || requiresApproval) && (
          <div className="sc-fcard-tags">
            {requiresApproval && <span className="sc-fcard-tag sc-warn"><Ico.Shield />Validation requise</span>}
            {visibleTags.map((a) => <span key={a} className="sc-fcard-tag">{a}</span>)}
            {extraTags > 0 && <span className="sc-fcard-tag" title={amenities.slice(3).join(', ')}>+{extraTags}</span>}
          </div>
        )}

        <div className="sc-fcard-actions">
          <button type="button" className="sc-fcard-btn sc-primary" onClick={() => onView?.(facility)} disabled={!isActive}>
            <Ico.Calendar />{isActive ? 'Disponibilités' : 'Indisponible'}
          </button>
          {isAdmin && (
            <>
              <button type="button" className="sc-fcard-btn sc-icon" onClick={() => onEdit?.(facility)}
                aria-label={`Modifier ${name}`} title="Modifier" disabled={busy}>
                <Ico.Edit />
              </button>
              <button type="button" className={`sc-fcard-btn sc-icon ${isActive ? 'sc-danger' : 'sc-success'}`}
                onClick={() => onToggleActive?.(facility)} disabled={busy}
                aria-label={`${isActive ? 'Désactiver' : 'Réactiver'} ${name}`} title={isActive ? 'Désactiver' : 'Réactiver'}>
                {isActive ? <Ico.Power /> : <Ico.Restore />}
              </button>
            </>
          )}
        </div>
      </div>
    </article>
  )
}
