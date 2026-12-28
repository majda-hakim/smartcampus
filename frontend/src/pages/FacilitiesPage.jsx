/* eslint-disable react/prop-types -- pas de paquet prop-types dans le projet */
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { addDays, format, isBefore, parseISO, startOfDay } from 'date-fns'
import { fr } from 'date-fns/locale'
import { api, useAuth } from '../context/AuthContext'
import FacilityCard, { FACILITY_TYPES, TypeIcon, typeInfo } from '../components/FacilityCard'
import AvailabilityGrid from '../components/AvailabilityGrid'
import Header from '../components/Header'

/** Réservation en ligne : route /book/:facilityId du module Réservations (activée à l'intégration). */
const BOOKING_ENABLED = true

const CAPACITY_OPTIONS = [
  { value: '', label: 'Toutes capacités' },
  { value: '10', label: '10 places et +' },
  { value: '30', label: '30 places et +' },
  { value: '50', label: '50 places et +' },
  { value: '100', label: '100 places et +' },
  { value: '200', label: '200 places et +' },
]

const SORTS = {
  name: { label: 'Nom (A → Z)', fn: (a, b) => a.name.localeCompare(b.name, 'fr') },
  capacity_asc: { label: 'Capacité croissante', fn: (a, b) => a.capacity - b.capacity },
  capacity_desc: { label: 'Capacité décroissante', fn: (a, b) => b.capacity - a.capacity },
}

const AMENITY_SUGGESTIONS = ['Vidéoprojecteur', 'Tableau blanc', 'Wi-Fi', 'Climatisation', 'Ordinateurs',
  'Prises électriques', 'Sonorisation', 'Accès PMR', 'Écran interactif', 'Visioconférence']


const toISODate = (d) => format(d, 'yyyy-MM-dd')

/* ══════════════════════════════════════════════════════════════════════════
   Styles (même palette que les pages de connexion / inscription)
   Ce bloc définit uniquement la présentation responsive de la page des salles.
   ══════════════════════════════════════════════════════════════════════════ */
const css = `
.sc-fac {
  position: fixed; inset: 0; overflow-y: auto; background: var(--sc-bg); color: var(--sc-text);
  font-family: var(--sc-font); text-align: left; line-height: 1.5; z-index: 1;
}
.sc-fac *, .sc-fac *::before, .sc-fac *::after { box-sizing: border-box; }
.sc-fac h1, .sc-fac h2, .sc-fac h3, .sc-fac p { margin: 0; }

/* Bandeau */
.sc-fac-hero { background: var(--sc-hero-bg); color: #fff; position: relative; overflow: hidden; }
.sc-fac-hero::after { content: ''; position: absolute; inset: 0; pointer-events: none; opacity: .45;
  background-image: linear-gradient(rgba(255,255,255,.05) 1px, transparent 1px), linear-gradient(90deg, rgba(255,255,255,.05) 1px, transparent 1px);
  background-size: 44px 44px; }
.sc-fac-hero-in { position: relative; z-index: 1; max-width: 1240px; margin: 0 auto; padding: 2.25rem clamp(1rem, 3vw, 2rem) 4.75rem; display: flex; align-items: flex-end; justify-content: space-between; gap: 1.5rem; flex-wrap: wrap; }
.sc-fac-hero h1 { font-size: clamp(1.6rem, 3vw, 2.2rem); font-weight: 800; letter-spacing: -.02em; }
.sc-fac-hero h1 span { color: var(--sc-gold); }
.sc-fac-hero p { margin-top: .4rem; color: rgba(255,255,255,.75); max-width: 36rem; }

.sc-fac-main { max-width: 1240px; margin: -3.25rem auto 0; padding: 0 clamp(1rem, 3vw, 2rem) 3rem; position: relative; z-index: 2; }

/* Boutons */
.sc-fac button.sc-btn, .sc-fac a.sc-btn {
  display: inline-flex; align-items: center; justify-content: center; gap: .5rem; height: 42px; padding: 0 1.1rem;
  border-radius: 12px; border: 1.5px solid transparent; font: inherit; font-size: .9rem; font-weight: 600; cursor: pointer;
  text-decoration: none; white-space: nowrap; transition: filter .15s, background .15s, border-color .15s, box-shadow .15s;
}
.sc-fac .sc-btn svg { width: 17px; height: 17px; }
.sc-fac .sc-btn.sc-primary { color: #fff; background: linear-gradient(180deg, var(--sc-primary-2), var(--sc-primary)); box-shadow: 0 8px 20px -8px rgba(33,82,217,.6); }
.sc-fac .sc-btn.sc-primary:hover:not(:disabled) { filter: brightness(1.07); }
.sc-fac .sc-btn.sc-gold { color: var(--sc-navy); background: linear-gradient(135deg, var(--sc-gold), var(--sc-gold-2)); box-shadow: 0 8px 20px -8px rgba(245,184,46,.6); }
.sc-fac .sc-btn.sc-gold:hover { filter: brightness(1.04); }
.sc-fac .sc-btn.sc-ghost { color: var(--sc-text-2); background: var(--sc-surface); border-color: var(--sc-border); }
.sc-fac .sc-btn.sc-ghost:hover:not(:disabled) { background: var(--sc-subtle); border-color: var(--sc-border-strong); }
.sc-fac .sc-btn.sc-danger { color: #fff; background: var(--sc-danger); box-shadow: 0 8px 20px -8px rgba(220,38,38,.55); }
.sc-fac .sc-btn.sc-danger:hover:not(:disabled) { filter: brightness(1.07); }
.sc-fac .sc-btn:disabled { opacity: .6; cursor: not-allowed; }
.sc-fac .sc-btn:focus-visible { outline: 3px solid var(--sc-primary-ring); outline-offset: 2px; }
.sc-spin { width: 16px; height: 16px; border-radius: 50%; border: 2.5px solid rgba(255,255,255,.35); border-top-color: #fff; animation: sc-fac-spin .7s linear infinite; }
@keyframes sc-fac-spin { to { transform: rotate(360deg); } }

/* Filtres */
.sc-fac-filters { background: var(--sc-surface); border: 1px solid var(--sc-border-soft); border-radius: 18px; padding: 1rem; box-shadow: 0 18px 48px -24px rgba(15,23,42,.25); display: grid; gap: .9rem; }
.sc-fac-filter-row { display: grid; grid-template-columns: minmax(0, 1fr) repeat(3, minmax(150px, 200px)); gap: .75rem; }
.sc-fac-search { position: relative; }
.sc-fac-search > svg { position: absolute; left: .9rem; top: 50%; transform: translateY(-50%); color: var(--sc-faint); width: 18px; height: 18px; pointer-events: none; }
.sc-fac input.sc-input, .sc-fac select.sc-input, .sc-fac textarea.sc-input {
  width: 100%; height: 44px; padding: 0 .9rem; font: inherit; font-size: .93rem; color: var(--sc-text); background: var(--sc-surface);
  border: 1.5px solid var(--sc-border); border-radius: 12px; outline: none; transition: border-color .15s, box-shadow .15s; appearance: none;
}
.sc-fac textarea.sc-input { height: auto; min-height: 92px; padding: .7rem .9rem; resize: vertical; line-height: 1.5; }
.sc-fac select.sc-input { padding-right: 2.4rem; cursor: pointer;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='16' height='16' fill='none' stroke='%2364748b' stroke-width='2' viewBox='0 0 24 24'%3E%3Cpath d='m6 9 6 6 6-6'/%3E%3C/svg%3E");
  background-repeat: no-repeat; background-position: right .85rem center; }
.sc-fac .sc-fac-search input.sc-input { padding-left: 2.6rem; padding-right: 2.6rem; }
.sc-fac .sc-input::placeholder { color: var(--sc-faint); }
.sc-fac .sc-input:hover { border-color: var(--sc-border-strong); }
.sc-fac .sc-input:focus { border-color: var(--sc-primary); box-shadow: 0 0 0 4px var(--sc-primary-ring); }
.sc-fac .sc-input[aria-invalid="true"] { border-color: var(--sc-danger); background: var(--sc-danger-bg); }
.sc-fac button.sc-clear { position: absolute; right: .4rem; top: 50%; transform: translateY(-50%); width: 32px; height: 32px; padding: 0; border: 0; border-radius: 8px; background: transparent; color: var(--sc-faint); cursor: pointer; display: grid; place-items: center; }
.sc-fac button.sc-clear:hover { background: var(--sc-neutral-bg); color: var(--sc-text); }
.sc-fac-pills { display: flex; gap: .45rem; overflow-x: auto; padding-bottom: 2px; scrollbar-width: thin; }
.sc-fac button.sc-pill { display: inline-flex; align-items: center; gap: .4rem; height: 36px; padding: 0 .85rem; border-radius: 999px; border: 1.5px solid var(--sc-border); background: var(--sc-surface); color: var(--sc-text-2); font: inherit; font-size: .84rem; font-weight: 550; cursor: pointer; white-space: nowrap; transition: all .15s; }
.sc-fac button.sc-pill svg { width: 15px; height: 15px; }
.sc-fac button.sc-pill:hover { border-color: var(--sc-border-strong); background: var(--sc-subtle); }
.sc-fac button.sc-pill[aria-pressed="true"] { background: var(--sc-accent-strong); border-color: var(--sc-accent-strong); color: #fff; }
.sc-fac button.sc-pill:focus-visible { outline: 3px solid var(--sc-primary-ring); outline-offset: 1px; }
.sc-fac-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 1rem; flex-wrap: wrap; margin: 1.5rem 0 1rem; }
.sc-fac-count { font-size: .95rem; color: var(--sc-muted); }
.sc-fac-count strong { color: var(--sc-text); }
.sc-fac-toolbar-r { display: flex; align-items: center; gap: .75rem; flex-wrap: wrap; }
.sc-switch { display: inline-flex; align-items: center; gap: .55rem; font-size: .86rem; color: var(--sc-text-2); cursor: pointer; user-select: none; }
.sc-switch input { position: absolute; opacity: 0; pointer-events: none; }
.sc-switch i { position: relative; width: 38px; height: 22px; border-radius: 999px; background: var(--sc-border-strong); transition: background .15s; flex: none; }
.sc-switch i::after { content: ''; position: absolute; top: 3px; left: 3px; width: 16px; height: 16px; border-radius: 50%; background: var(--sc-surface); box-shadow: 0 1px 3px rgba(0,0,0,.2); transition: transform .15s; }
.sc-switch input:checked + i { background: var(--sc-primary); }
.sc-switch input:checked + i::after { transform: translateX(16px); }
.sc-switch input:focus-visible + i { outline: 3px solid var(--sc-primary-ring); outline-offset: 2px; }

/* Grille */
.sc-fac-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 1.25rem; }
.sc-fac-skel { height: 340px; border-radius: 18px; background: linear-gradient(90deg, var(--sc-neutral-bg) 25%, var(--sc-hover) 50%, var(--sc-neutral-bg) 75%); background-size: 200% 100%; animation: sc-fac-skel 1.2s infinite; }
@keyframes sc-fac-skel { from { background-position: 200% 0; } to { background-position: -200% 0; } }
.sc-fac-empty { text-align: center; padding: 3.5rem 1.5rem; background: var(--sc-surface); border: 1px dashed var(--sc-border); border-radius: 18px; display: grid; justify-items: center; gap: .6rem; }
.sc-fac-empty .sc-empty-ico { width: 56px; height: 56px; border-radius: 16px; display: grid; place-items: center; background: var(--sc-primary-soft); color: var(--sc-primary); }
.sc-fac-empty h3 { font-size: 1.1rem; }
.sc-fac-empty p { color: var(--sc-muted); max-width: 26rem; }
.sc-fac-alert { display: flex; gap: .7rem; align-items: center; justify-content: space-between; flex-wrap: wrap; padding: .85rem 1rem; border-radius: 14px; background: var(--sc-danger-bg); border: 1px solid var(--sc-danger-bd); color: var(--sc-danger-text); margin-bottom: 1rem; font-size: .9rem; }

/* Fenêtres modales */
.sc-modal-back { position: fixed; inset: 0; z-index: 50; background: rgba(11,31,75,.45); backdrop-filter: blur(3px); display: grid; place-items: center; padding: 1.25rem; animation: sc-fade .15s ease; overflow-y: auto; }
@keyframes sc-fade { from { opacity: 0; } }
.sc-modal { width: 100%; max-width: 640px; max-height: calc(100vh - 2.5rem); display: flex; flex-direction: column; background: var(--sc-surface); border-radius: 20px; box-shadow: 0 30px 80px -20px rgba(11,31,75,.45); animation: sc-pop .2s ease; overflow: hidden; }
.sc-modal.sc-lg { max-width: 880px; }
.sc-modal.sc-sm { max-width: 440px; }
@keyframes sc-pop { from { opacity: 0; transform: translateY(12px) scale(.98); } }
.sc-modal-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 1rem; padding: 1.25rem 1.5rem 1rem; border-bottom: 1px solid var(--sc-border-soft); }
.sc-modal-head h2 { font-size: 1.2rem; font-weight: 750; letter-spacing: -.01em; }
.sc-modal-head p { color: var(--sc-muted); font-size: .88rem; margin-top: .15rem; }
.sc-fac button.sc-x { flex: none; width: 36px; height: 36px; padding: 0; border: 0; border-radius: 10px; background: var(--sc-neutral-bg); color: var(--sc-text-3); cursor: pointer; display: grid; place-items: center; }
.sc-fac button.sc-x:hover { background: var(--sc-border); color: var(--sc-text); }
.sc-modal-body { padding: 1.25rem 1.5rem; overflow-y: auto; }
.sc-modal-foot { display: flex; justify-content: flex-end; gap: .6rem; padding: 1rem 1.5rem; border-top: 1px solid var(--sc-border-soft); background: var(--sc-subtle); flex-wrap: wrap; }

/* Formulaire */
.sc-form { display: grid; gap: 1rem; }
.sc-form-row { display: grid; grid-template-columns: 1fr 1fr; gap: 1rem; }
.sc-field { display: grid; gap: .4rem; min-width: 0; }
.sc-field label, .sc-field .sc-label { font-size: .86rem; font-weight: 600; color: var(--sc-text); display: flex; justify-content: space-between; }
.sc-field label small, .sc-field .sc-label small { font-weight: 400; color: var(--sc-muted); }
.sc-field-err { color: var(--sc-danger); font-size: .8rem; }
.sc-chips { display: flex; flex-wrap: wrap; gap: .4rem; align-items: center; min-height: 44px; padding: .35rem .5rem; border: 1.5px solid var(--sc-border); border-radius: 12px; background: var(--sc-surface); transition: border-color .15s, box-shadow .15s; }
.sc-chips:focus-within { border-color: var(--sc-primary); box-shadow: 0 0 0 4px var(--sc-primary-ring); }
.sc-chip { display: inline-flex; align-items: center; gap: .3rem; padding: .25rem .35rem .25rem .6rem; border-radius: 8px; background: var(--sc-primary-soft); color: var(--sc-info-text); font-size: .8rem; font-weight: 550; }
.sc-fac button.sc-chip-x { width: 18px; height: 18px; padding: 0; border: 0; border-radius: 5px; background: transparent; color: inherit; cursor: pointer; display: grid; place-items: center; font-size: .9rem; line-height: 1; }
.sc-fac button.sc-chip-x:hover { background: rgba(30,58,138,.12); }
.sc-chips input { flex: 1; min-width: 140px; border: 0; outline: none; font: inherit; font-size: .9rem; padding: .3rem; background: transparent; color: var(--sc-text); }
.sc-suggest { display: flex; flex-wrap: wrap; gap: .35rem; }
.sc-fac button.sc-suggest-btn { height: 28px; padding: 0 .6rem; border-radius: 8px; border: 1px dashed var(--sc-border-strong); background: var(--sc-surface); color: var(--sc-text-3); font: inherit; font-size: .76rem; cursor: pointer; }
.sc-fac button.sc-suggest-btn:hover { border-style: solid; border-color: var(--sc-primary); color: var(--sc-primary); }
.sc-form-alert { padding: .75rem .9rem; border-radius: 12px; background: var(--sc-danger-bg); border: 1px solid var(--sc-danger-bd); color: var(--sc-danger-text); font-size: .88rem; }

/* Panneau de disponibilités */
.sc-detail-head { display: flex; gap: 1rem; align-items: center; }
.sc-detail-ico { flex: none; width: 52px; height: 52px; border-radius: 14px; display: grid; place-items: center; }
.sc-detail-ico svg { width: 26px; height: 26px; }
.sc-detail-meta { display: flex; flex-wrap: wrap; gap: .3rem .9rem; color: var(--sc-muted); font-size: .86rem; margin-top: .2rem; }
.sc-detail-info { display: grid; gap: .6rem; margin-bottom: 1.25rem; }
.sc-detail-info p { color: var(--sc-text-3); font-size: .9rem; }
.sc-tags { display: flex; flex-wrap: wrap; gap: .35rem; }
.sc-tag { padding: .22rem .6rem; border-radius: 8px; background: var(--sc-neutral-bg); color: var(--sc-text-2); font-size: .78rem; font-weight: 500; }
.sc-tag.sc-warn { background: var(--sc-warning-bg); color: var(--sc-warning-text); }
.sc-week-head { display: flex; align-items: center; justify-content: space-between; gap: .75rem; margin-bottom: .65rem; flex-wrap: wrap; }
.sc-week-head h3 { font-size: .95rem; font-weight: 700; }
.sc-week-nav { display: flex; align-items: center; gap: .4rem; }
.sc-fac button.sc-week-arrow { width: 36px; height: 36px; padding: 0; border-radius: 10px; border: 1.5px solid var(--sc-border); background: var(--sc-surface); color: var(--sc-text-2); cursor: pointer; display: grid; place-items: center; }
.sc-fac button.sc-week-arrow:hover:not(:disabled) { border-color: var(--sc-border-strong); background: var(--sc-subtle); }
.sc-fac button.sc-week-arrow:disabled { opacity: .4; cursor: not-allowed; }
.sc-fac input.sc-date { width: auto; height: 36px; padding: 0 .6rem; font-size: .86rem; }
.sc-week { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: .45rem; margin-bottom: 1.25rem; }
.sc-fac button.sc-day { display: flex; flex-direction: column; align-items: center; gap: .15rem; padding: .55rem .2rem .5rem; border-radius: 12px; border: 1.5px solid var(--sc-border); background: var(--sc-surface); color: var(--sc-text-2); font: inherit; cursor: pointer; transition: all .15s; min-width: 0; }
.sc-fac button.sc-day small { font-size: .7rem; text-transform: capitalize; color: var(--sc-muted); }
.sc-fac button.sc-day b { font-size: 1.05rem; font-weight: 700; }
.sc-fac button.sc-day .sc-day-bar { width: 70%; height: 4px; border-radius: 4px; background: var(--sc-border-soft); overflow: hidden; }
.sc-fac button.sc-day .sc-day-bar i { display: block; height: 100%; background: var(--sc-success); }
.sc-fac button.sc-day:hover:not(:disabled) { border-color: var(--sc-info-bd); }
.sc-fac button.sc-day[aria-pressed="true"] { border-color: var(--sc-primary); background: var(--sc-primary-soft); box-shadow: 0 0 0 3px var(--sc-primary-ring); }
.sc-fac button.sc-day:disabled { opacity: .45; cursor: not-allowed; }
.sc-book-bar { display: flex; align-items: center; justify-content: space-between; gap: .75rem; flex-wrap: wrap; width: 100%; }
.sc-book-bar span { font-size: .86rem; color: var(--sc-muted); }
.sc-book-bar strong { color: var(--sc-text); }

/* Notifications */
.sc-toasts { position: fixed; top: 76px; right: 1rem; z-index: 60; display: grid; gap: .5rem; width: min(360px, calc(100vw - 2rem)); }
.sc-toast { display: flex; gap: .65rem; align-items: flex-start; padding: .8rem .9rem; border-radius: 14px; background: var(--sc-surface); border: 1px solid var(--sc-border-soft); border-left: 4px solid; box-shadow: 0 16px 40px -16px rgba(15,23,42,.35); font-size: .88rem; animation: sc-pop .2s ease; }
.sc-toast.sc-success { border-left-color: var(--sc-success); }
.sc-toast.sc-error { border-left-color: var(--sc-danger); }
.sc-toast svg { flex: none; width: 18px; height: 18px; margin-top: 1px; }
.sc-toast.sc-success svg { color: var(--sc-success); }
.sc-toast.sc-error svg { color: var(--sc-danger); }
.sc-toast div { flex: 1; color: var(--sc-text-2); }
.sc-fac button.sc-toast-x { border: 0; background: none; padding: 0 .1rem; color: var(--sc-faint); cursor: pointer; font-size: 1.1rem; line-height: 1; }

/* Responsive */
@media (max-width: 900px) {
  .sc-fac-filter-row { grid-template-columns: 1fr 1fr; }
  .sc-fac-search { grid-column: 1 / -1; }
}
@media (max-width: 640px) {
  .sc-fac-hero-in { padding-top: 1.5rem; }
  .sc-fac-hero p { font-size: .9rem; }
  .sc-fac-filter-row, .sc-form-row { grid-template-columns: 1fr; }
  .sc-modal-back { padding: 0; place-items: end stretch; }
  .sc-modal, .sc-modal.sc-lg, .sc-modal.sc-sm { max-width: none; max-height: 92vh; border-radius: 20px 20px 0 0; }
  .sc-week { grid-template-columns: repeat(7, minmax(44px, 1fr)); overflow-x: auto; }
  .sc-modal-body, .sc-modal-head, .sc-modal-foot { padding-left: 1rem; padding-right: 1rem; }
}
@media (prefers-reduced-motion: reduce) {
  .sc-fac-skel, .sc-spin { animation: none; }
  .sc-modal, .sc-modal-back, .sc-toast { animation: none; }
}
`

/* ── Icônes ───────────────────────────────────────────────────────────── */
const svgProps = { width: 18, height: 18, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor',
  strokeWidth: 2, strokeLinecap: 'round', strokeLinejoin: 'round', 'aria-hidden': true }
const I = {
  Search: (p) => <svg {...svgProps} {...p}><circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/></svg>,
  X: (p) => <svg {...svgProps} {...p}><path d="M18 6 6 18M6 6l12 12"/></svg>,
  Plus: (p) => <svg {...svgProps} {...p}><path d="M12 5v14M5 12h14"/></svg>,
  Grid: (p) => <svg {...svgProps} {...p}><rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/></svg>,
  Left: (p) => <svg {...svgProps} {...p}><path d="m15 18-6-6 6-6"/></svg>,
  Right: (p) => <svg {...svgProps} {...p}><path d="m9 18 6-6-6-6"/></svg>,
  Check: (p) => <svg {...svgProps} {...p}><circle cx="12" cy="12" r="10"/><path d="m8 12 3 3 5-6"/></svg>,
  Alert: (p) => <svg {...svgProps} {...p}><circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/></svg>,
  Reset: (p) => <svg {...svgProps} {...p}><path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/></svg>,
  Pin: (p) => <svg {...svgProps} {...p}><path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z"/><circle cx="12" cy="10" r="3"/></svg>,
  Users: (p) => <svg {...svgProps} {...p}><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/></svg>,
}

/* ── Composants utilitaires ───────────────────────────────────────────── */
function useDebounced(value, delay = 300) {
  // Limite les appels API pendant la saisie dans le champ de recherche.
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const t = setTimeout(() => setDebounced(value), delay)
    return () => clearTimeout(t)
  }, [value, delay])
  return debounced
}

function Modal({ title, subtitle, size = '', onClose, children, footer, labelId }) {
  // Garde la référence active à la fermeture pour les gestionnaires clavier.
  const ref = useRef(null)
  const onCloseRef = useRef(onClose)
  useEffect(() => { onCloseRef.current = onClose })

  // À l'ouverture uniquement : focus initial, touche Échap, restauration du focus à la fermeture.
  useEffect(() => {
    const onKey = (e) => { if (e.key === 'Escape') onCloseRef.current() }
    document.addEventListener('keydown', onKey)
    const previous = document.activeElement
    const first = ref.current?.querySelector('input, select, textarea, button:not(.sc-x)')
    ;(first || ref.current)?.focus()
    return () => {
      document.removeEventListener('keydown', onKey)
      previous?.focus?.()
    }
  }, [])

  return (
    <div className="sc-modal-back" onMouseDown={(e) => { if (e.target === e.currentTarget) onCloseRef.current() }}>
      <div ref={ref} className={`sc-modal ${size}`} role="dialog" aria-modal="true" aria-labelledby={labelId} tabIndex={-1}>
        <div className="sc-modal-head">
          <div style={{ minWidth: 0 }}>
            {typeof title === 'string' ? <h2 id={labelId}>{title}</h2> : title}
            {subtitle && <p>{subtitle}</p>}
          </div>
          <button type="button" className="sc-x" onClick={() => onCloseRef.current()} aria-label="Fermer"><I.X /></button>
        </div>
        <div className="sc-modal-body">{children}</div>
        {footer && <div className="sc-modal-foot">{footer}</div>}
      </div>
    </div>
  )
}

function Toasts({ items, onDismiss }) {
  return (
    <div className="sc-toasts" aria-live="polite">
      {items.map((t) => (
        <div key={t.id} className={`sc-toast sc-${t.type}`} role={t.type === 'error' ? 'alert' : 'status'}>
          {t.type === 'error' ? <I.Alert /> : <I.Check />}
          <div>{t.message}</div>
          <button type="button" className="sc-toast-x" onClick={() => onDismiss(t.id)} aria-label="Fermer la notification">×</button>
        </div>
      ))}
    </div>
  )
}

/* ── Formulaire d'ajout / modification (admin) ────────────────────────── */
const EMPTY_FORM = { name: '', location: '', facility_type: 'room', capacity: '', description: '',
  amenities: [], image_url: '', requires_approval: false }

function validateFacility(f) {
  // Contrôle côté navigateur avant l'envoi du formulaire à l'API.
  const e = {}
  const name = f.name.trim()
  if (!name) e.name = 'Le nom est obligatoire.'
  else if (name.length < 2 || name.length > 200) e.name = 'Entre 2 et 200 caractères.'
  const location = f.location.trim()
  if (!location) e.location = 'La localisation est obligatoire.'
  else if (location.length < 2 || location.length > 200) e.location = 'Entre 2 et 200 caractères.'
  const cap = Number(f.capacity)
  if (f.capacity === '' || f.capacity === null) e.capacity = 'La capacité est obligatoire.'
  else if (!Number.isInteger(cap) || cap < 1 || cap > 5000) e.capacity = 'Nombre entier entre 1 et 5000.'
  if (!FACILITY_TYPES[f.facility_type]) e.facility_type = 'Type invalide.'
  if (f.description.length > 2000) e.description = '2000 caractères maximum.'
  if (f.image_url.trim() && !/^https?:\/\/\S+$/.test(f.image_url.trim())) e.image_url = 'URL invalide (http:// ou https://).'
  if (f.amenities.length > 30) e.amenities = '30 équipements maximum.'
  return e
}

function FacilityFormModal({ initial, onClose, onSaved }) {
  // initial vaut null pour une création ou contient la salle à modifier.
  const editing = !!initial
  const [form, setForm] = useState(() => (initial ? {
    name: initial.name, location: initial.location, facility_type: initial.facility_type || 'other',
    capacity: String(initial.capacity), description: initial.description || '',
    amenities: initial.amenities || [], image_url: initial.image_url || '', requires_approval: !!initial.requires_approval,
  } : EMPTY_FORM))
  const [amenityInput, setAmenityInput] = useState('')
  const [touched, setTouched] = useState({})
  const [serverErrors, setServerErrors] = useState({})
  const [serverError, setServerError] = useState('')
  const [saving, setSaving] = useState(false)

  const errors = useMemo(() => validateFacility(form), [form])
  const err = (f) => serverErrors[f] || (touched[f] ? errors[f] : undefined)
  const set = (field, value) => {
    setForm((prev) => ({ ...prev, [field]: value }))
    if (serverErrors[field]) setServerErrors((prev) => { const n = { ...prev }; delete n[field]; return n })
  }
  const blur = (field) => () => setTouched((t) => ({ ...t, [field]: true }))

  const addAmenity = (raw) => {
    const value = raw.trim().replace(/,$/, '').trim()
    if (!value || value.length > 100) return
    if (!form.amenities.some((a) => a.toLowerCase() === value.toLowerCase())) set('amenities', [...form.amenities, value])
    setAmenityInput('')
  }
  const onAmenityKey = (e) => {
    if (e.key === 'Enter' || e.key === ',') { e.preventDefault(); addAmenity(amenityInput) }
    else if (e.key === 'Backspace' && !amenityInput && form.amenities.length) set('amenities', form.amenities.slice(0, -1))
  }

  const submit = async (e) => {
    // Valide tous les champs, puis utilise POST pour créer ou PUT pour modifier.
    e.preventDefault()
    setTouched({ name: true, location: true, capacity: true, facility_type: true, description: true, image_url: true, amenities: true })
    if (Object.keys(errors).length) return
    setSaving(true); setServerError(''); setServerErrors({})
    const amenities = amenityInput.trim() ? [...form.amenities, amenityInput.trim()] : form.amenities
    const payload = {
      name: form.name.trim(), location: form.location.trim(), facility_type: form.facility_type,
      capacity: Number(form.capacity), description: form.description.trim() || null, amenities,
      image_url: form.image_url.trim() || null, requires_approval: form.requires_approval,
    }
    try {
      const { data } = editing
        ? await api.put(`/facilities/${initial.id}`, payload)
        : await api.post('/facilities', payload)
      onSaved(data.data, editing)
    } catch (ex) {
      setServerErrors(ex.fieldErrors || {})
      setServerError(ex.displayMessage || 'Enregistrement impossible.')
      setSaving(false)
    }
  }

  const suggestions = AMENITY_SUGGESTIONS.filter((s) => !form.amenities.some((a) => a.toLowerCase() === s.toLowerCase()))

  return (
    <Modal
      labelId="facility-form-title"
      title={editing ? 'Modifier la salle' : 'Ajouter une salle'}
      subtitle={editing ? initial.name : 'Renseignez les informations de la nouvelle salle.'}
      onClose={saving ? () => {} : onClose}
      footer={<>
        <button type="button" className="sc-btn sc-ghost" onClick={onClose} disabled={saving}>Annuler</button>
        <button type="submit" form="facility-form" className="sc-btn sc-primary" disabled={saving} aria-busy={saving}>
          {saving && <span className="sc-spin" aria-hidden="true" />}
          {saving ? 'Enregistrement…' : editing ? 'Enregistrer les modifications' : 'Créer la salle'}
        </button>
      </>}
    >
      <form id="facility-form" className="sc-form" onSubmit={submit} noValidate>
        {serverError && <div className="sc-form-alert" role="alert">{serverError}</div>}

        <div className="sc-field">
          <label htmlFor="f-name">Nom de la salle</label>
          <input id="f-name" className="sc-input" value={form.name} maxLength={200} placeholder="Ex. Amphi A — Bloc principal"
            onChange={(e) => set('name', e.target.value)} onBlur={blur('name')} aria-invalid={!!err('name') || undefined} />
          {err('name') && <span className="sc-field-err">{err('name')}</span>}
        </div>

        <div className="sc-form-row">
          <div className="sc-field">
            <label htmlFor="f-location">Localisation</label>
            <input id="f-location" className="sc-input" value={form.location} maxLength={200} placeholder="Bâtiment B, 1er étage"
              onChange={(e) => set('location', e.target.value)} onBlur={blur('location')} aria-invalid={!!err('location') || undefined} />
            {err('location') && <span className="sc-field-err">{err('location')}</span>}
          </div>
          <div className="sc-form-row" style={{ gap: '.75rem' }}>
            <div className="sc-field">
              <label htmlFor="f-type">Type</label>
              <select id="f-type" className="sc-input" value={form.facility_type}
                onChange={(e) => set('facility_type', e.target.value)} aria-invalid={!!err('facility_type') || undefined}>
                {Object.entries(FACILITY_TYPES).map(([value, t]) => <option key={value} value={value}>{t.label}</option>)}
              </select>
              {err('facility_type') && <span className="sc-field-err">{err('facility_type')}</span>}
            </div>
            <div className="sc-field">
              <label htmlFor="f-capacity">Capacité</label>
              <input id="f-capacity" className="sc-input" type="number" inputMode="numeric" min={1} max={5000} placeholder="40"
                value={form.capacity} onChange={(e) => set('capacity', e.target.value)} onBlur={blur('capacity')}
                aria-invalid={!!err('capacity') || undefined} />
              {err('capacity') && <span className="sc-field-err">{err('capacity')}</span>}
            </div>
          </div>
        </div>

        <div className="sc-field">
          <label htmlFor="f-desc">Description <small>{form.description.length}/2000</small></label>
          <textarea id="f-desc" className="sc-input" value={form.description} maxLength={2000}
            placeholder="Usage conseillé, particularités, consignes…"
            onChange={(e) => set('description', e.target.value)} onBlur={blur('description')} aria-invalid={!!err('description') || undefined} />
          {err('description') && <span className="sc-field-err">{err('description')}</span>}
        </div>

        <div className="sc-field">
          <span className="sc-label" id="f-amenities-label">Équipements <small>Entrée ou virgule pour ajouter</small></span>
          <div className="sc-chips" onClick={(e) => e.currentTarget.querySelector('input')?.focus()}>
            {form.amenities.map((a) => (
              <span key={a} className="sc-chip">{a}
                <button type="button" className="sc-chip-x" aria-label={`Retirer ${a}`}
                  onClick={() => set('amenities', form.amenities.filter((x) => x !== a))}>×</button>
              </span>
            ))}
            <input value={amenityInput} maxLength={100} aria-labelledby="f-amenities-label"
              placeholder={form.amenities.length ? '' : 'Vidéoprojecteur, Wi-Fi…'}
              onChange={(e) => setAmenityInput(e.target.value)} onKeyDown={onAmenityKey} onBlur={() => addAmenity(amenityInput)} />
          </div>
          {suggestions.length > 0 && (
            <div className="sc-suggest">
              {suggestions.slice(0, 6).map((s) => (
                <button key={s} type="button" className="sc-suggest-btn" onClick={() => addAmenity(s)}>+ {s}</button>
              ))}
            </div>
          )}
          {(err('amenities') || Object.entries(serverErrors).find(([k]) => k.startsWith('amenities'))?.[1]) && (
            <span className="sc-field-err">{err('amenities') || Object.entries(serverErrors).find(([k]) => k.startsWith('amenities'))[1]}</span>
          )}
        </div>

        <div className="sc-field">
          <label htmlFor="f-image">Image <small>Facultatif</small></label>
          <input id="f-image" className="sc-input" type="url" value={form.image_url} maxLength={255} placeholder="https://…"
            onChange={(e) => set('image_url', e.target.value)} onBlur={blur('image_url')} aria-invalid={!!err('image_url') || undefined} />
          {err('image_url') && <span className="sc-field-err">{err('image_url')}</span>}
        </div>

        <label className="sc-switch">
          <input type="checkbox" checked={form.requires_approval} onChange={(e) => set('requires_approval', e.target.checked)} />
          <i aria-hidden="true" />
          Les réservations de cette salle doivent être validées par un administrateur
        </label>
      </form>
    </Modal>
  )
}

/* ── Panneau de disponibilités ────────────────────────────────────────── */
function AvailabilityModal({ facility, onClose, isAuthenticated }) {
  // Initialise la vue sur la semaine courante et sur le jour sélectionné.
  const navigate = useNavigate()
  const today = useMemo(() => startOfDay(new Date()), [])
  const [weekStart, setWeekStart] = useState(today)
  const [selectedDate, setSelectedDate] = useState(toISODate(today))
  const [week, setWeek] = useState(null)
  const [weekError, setWeekError] = useState('')
  const [selection, setSelection] = useState(null)
  const info = typeInfo(facility.facility_type)

  useEffect(() => {
    // Charge une synthèse hebdomadaire annulable lors du changement de semaine.
    const controller = new AbortController()
    setWeekError('')
    api.get('/availability/week', { params: { facility_id: facility.id, start_date: toISODate(weekStart) }, signal: controller.signal })
      .then(({ data }) => setWeek(data.data))
      .catch((err) => { if (err.code !== 'ERR_CANCELED') setWeekError(err.displayMessage || 'Synthèse indisponible.') })
    return () => controller.abort()
  }, [facility.id, weekStart])

  const handleSelect = useCallback((slot) => setSelection(slot), [])
  useEffect(() => { setSelection(null) }, [selectedDate])

  const pickDate = (iso) => {
    if (!iso) return
    const d = parseISO(iso)
    if (isBefore(d, today)) return
    setSelectedDate(iso)
    const end = addDays(weekStart, 6)
    if (isBefore(d, weekStart) || isBefore(end, d)) setWeekStart(d)
  }

  const days = week?.days || Array.from({ length: 7 }, (_, i) => ({ date: toISODate(addDays(weekStart, i)) }))

  return (
    <Modal
      size="sc-lg"
      labelId="availability-title"
      onClose={onClose}
      title={
        <div className="sc-detail-head">
          <span className="sc-detail-ico" style={{ background: info.bg, color: info.color }}><TypeIcon type={facility.facility_type} /></span>
          <div style={{ minWidth: 0 }}>
            <h2 id="availability-title">{facility.name}</h2>
            <div className="sc-detail-meta">
              <span>{info.label}</span>
              <span>· {facility.location}</span>
              <span>· {facility.capacity} places</span>
            </div>
          </div>
        </div>
      }
      footer={
        <div className="sc-book-bar">
          <span>
            {selection
              ? <>Sélection : <strong>{format(parseISO(selectedDate), 'EEEE d MMMM', { locale: fr })}, {selection.start} – {selection.end}</strong></>
              : BOOKING_ENABLED ? 'Choisissez un créneau libre pour réserver.' : 'La réservation en ligne sera bientôt disponible.'}
          </span>
          <div style={{ display: 'flex', gap: '.6rem' }}>
            <button type="button" className="sc-btn sc-ghost" onClick={onClose}>Fermer</button>
            <button type="button" className="sc-btn sc-primary" disabled={!BOOKING_ENABLED || !selection}
              title={BOOKING_ENABLED ? undefined : 'Module Réservations non disponible pour le moment'}
              onClick={() => {
                const destination = { pathname: `/book/${facility.id}`, state: { date: selectedDate, ...selection } }
                navigate(isAuthenticated ? destination.pathname : '/login', {
                  state: isAuthenticated ? destination.state : { from: destination },
                })
              }}>
              Réserver ce créneau
            </button>
          </div>
        </div>
      }
    >
      {(facility.description || facility.amenities?.length > 0 || facility.requires_approval) && (
        <div className="sc-detail-info">
          {facility.description && <p>{facility.description}</p>}
          <div className="sc-tags">
            {facility.requires_approval && <span className="sc-tag sc-warn">Validation administrateur requise</span>}
            {facility.amenities?.map((a) => <span key={a} className="sc-tag">{a}</span>)}
          </div>
        </div>
      )}

      <div className="sc-week-head">
        <h3>Semaine du {format(weekStart, 'd MMMM', { locale: fr })}</h3>
        <div className="sc-week-nav">
          <button type="button" className="sc-week-arrow" aria-label="Semaine précédente"
            disabled={!isBefore(today, weekStart)}
            onClick={() => { const d = addDays(weekStart, -7); setWeekStart(isBefore(d, today) ? today : d) }}>
            <I.Left />
          </button>
          <input type="date" className="sc-input sc-date" aria-label="Choisir une date"
            min={toISODate(today)} value={selectedDate} onChange={(e) => pickDate(e.target.value)} />
          <button type="button" className="sc-week-arrow" aria-label="Semaine suivante" onClick={() => setWeekStart(addDays(weekStart, 7))}>
            <I.Right />
          </button>
        </div>
      </div>

      {weekError && <div className="sc-fac-alert" role="alert">{weekError}</div>}

      <div className="sc-week" role="group" aria-label="Jours de la semaine">
        {days.map((d) => {
          const date = parseISO(d.date)
          const ratio = d.total ? d.available / d.total : 0
          return (
            <button key={d.date} type="button" className="sc-day" aria-pressed={d.date === selectedDate}
              disabled={isBefore(date, today)} onClick={() => setSelectedDate(d.date)}
              title={d.total !== undefined ? `${d.available} créneaux libres sur ${d.total}` : undefined}>
              <small>{format(date, 'EEE', { locale: fr })}</small>
              <b>{format(date, 'd')}</b>
              <span className="sc-day-bar" aria-hidden="true"><i style={{ width: `${Math.round(ratio * 100)}%` }} /></span>
            </button>
          )
        })}
      </div>

      <AvailabilityGrid facilityId={facility.id} date={selectedDate} onSelectSlot={handleSelect} />
    </Modal>
  )
}

/* ══════════════════════════════════════════════════════════════════════════
   Page
   ══════════════════════════════════════════════════════════════════════════ */
export default function FacilitiesPage() {
  const { isAdmin, user } = useAuth()

  // Résultat de la recherche et état global de chargement de la page.
  const [facilities, setFacilities] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [reloadTick, setReloadTick] = useState(0)

  const [search, setSearch] = useState('')
  const [type, setType] = useState('')
  const [minCapacity, setMinCapacity] = useState('')
  const [amenity, setAmenity] = useState('')
  const [availabilityDate, setAvailabilityDate] = useState('')
  const [availabilityStart, setAvailabilityStart] = useState('')
  const [availabilityEnd, setAvailabilityEnd] = useState('')
  const [attendees, setAttendees] = useState('')
  const [sort, setSort] = useState('name')
  const [includeInactive, setIncludeInactive] = useState(false)
  // Attend la fin de la saisie avant d'envoyer la recherche au backend.
  const debouncedSearch = useDebounced(search.trim())

  // États des fenêtres modales, opérations administrateur et notifications.
  const [formTarget, setFormTarget] = useState(undefined) // undefined: fermé, null: création, objet: édition
  const [viewTarget, setViewTarget] = useState(null)
  const [confirmTarget, setConfirmTarget] = useState(null)
  const [busyId, setBusyId] = useState(null)
  const [toasts, setToasts] = useState([])

  useEffect(() => { document.title = 'Salles · SmartCampus' }, [])

  // Crée une notification temporaire et retire automatiquement celle dont le délai est écoulé.
  const notify = useCallback((message, type = 'success') => {
    const id = Date.now() + Math.random()
    setToasts((t) => [...t, { id, message, type }])
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), 4500)
  }, [])
  const dismiss = (id) => setToasts((t) => t.filter((x) => x.id !== id))

  useEffect(() => {
    // Requête annulable afin d'éviter de mettre à jour la page après un changement de filtre.
    const controller = new AbortController()
    setLoading(true)
    setError('')
    const params = {}
    if (debouncedSearch) params.search = debouncedSearch
    if (type) params.type = type
    if (minCapacity) params.minCapacity = minCapacity
    if (amenity) params.amenity = amenity
    if (availabilityDate && availabilityStart && availabilityEnd) {
      params.date = availabilityDate
      params.start_time = availabilityStart
      params.end_time = availabilityEnd
      if (attendees) params.attendees = attendees
    }
    if (isAdmin && includeInactive) params.includeInactive = true

    api.get('/facilities', { params, signal: controller.signal })
      .then(({ data }) => setFacilities(data.data))
      .catch((err) => { if (err.code !== 'ERR_CANCELED') setError(err.displayMessage || 'Impossible de charger les salles.') })
      .finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [debouncedSearch, type, minCapacity, amenity, availabilityDate, availabilityStart,
    availabilityEnd, attendees, includeInactive, isAdmin, reloadTick])

  // Copie les salles avant le tri afin de ne jamais modifier directement l'état React.
  const sorted = useMemo(() => [...facilities].sort(SORTS[sort].fn), [facilities, sort])
  const hasFilters = !!(search || type || minCapacity || amenity || availabilityDate
    || availabilityStart || availabilityEnd || attendees)
  const resetFilters = () => {
    setSearch('')
    setType('')
    setMinCapacity('')
    setAmenity('')
    setAvailabilityDate('')
    setAvailabilityStart('')
    setAvailabilityEnd('')
    setAttendees('')
  }

  const upsert = (saved) => setFacilities((list) => {
    const exists = list.some((f) => f.id === saved.id)
    return exists ? list.map((f) => (f.id === saved.id ? saved : f)) : [...list, saved]
  })

  const handleSaved = (saved, editing) => {
    setFormTarget(undefined)
    upsert(saved)
    notify(editing ? `« ${saved.name} » a été mise à jour.` : `« ${saved.name} » a été ajoutée.`)
  }

  const setActive = async (facility, active) => {
    setBusyId(facility.id)
    try {
      const { data } = active
        ? await api.patch(`/facilities/${facility.id}/activate`)
        : await api.delete(`/facilities/${facility.id}`)
      if (active || includeInactive) upsert(data.data)
      else setFacilities((list) => list.filter((f) => f.id !== facility.id))
      notify(active ? `« ${facility.name} » est de nouveau disponible.` : `« ${facility.name} » a été désactivée.`)
    } catch (err) {
      notify(err.displayMessage || 'Opération impossible.', 'error')
    } finally {
      setBusyId(null)
      setConfirmTarget(null)
    }
  }

  return (
    <div className="sc-fac">
      <style>{css}</style>

      <Header />

      <section className="sc-fac-hero">
        <div className="sc-fac-hero-in">
          <div>
            <h1>Salles et <span>espaces</span> du campus</h1>
            <p>Trouvez la salle adaptée à votre activité et consultez ses disponibilités en temps réel.</p>
          </div>
          {isAdmin && (
            <button type="button" className="sc-btn sc-gold" onClick={() => setFormTarget(null)}>
              <I.Plus />Ajouter une salle
            </button>
          )}
        </div>
      </section>

      <main className="sc-fac-main">
        <div className="sc-fac-filters" role="search">
          <div className="sc-fac-filter-row">
            <div className="sc-fac-search">
              <I.Search />
              <input className="sc-input" type="search" value={search} onChange={(e) => setSearch(e.target.value)}
                placeholder="Rechercher par nom, bâtiment, description…" aria-label="Rechercher une salle" maxLength={100} />
              {search && <button type="button" className="sc-clear" onClick={() => setSearch('')} aria-label="Effacer la recherche"><I.X width={16} height={16} /></button>}
            </div>
            <select className="sc-input" value={minCapacity} onChange={(e) => setMinCapacity(e.target.value)} aria-label="Capacité minimale">
              {CAPACITY_OPTIONS.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
            </select>
            <select className="sc-input" value={amenity} onChange={(e) => setAmenity(e.target.value)} aria-label="Équipement">
              <option value="">Tous les équipements</option>
              {AMENITY_SUGGESTIONS.map((value) => <option key={value} value={value}>{value}</option>)}
            </select>
            <select className="sc-input" value={sort} onChange={(e) => setSort(e.target.value)} aria-label="Trier par">
              {Object.entries(SORTS).map(([k, s]) => <option key={k} value={k}>{s.label}</option>)}
            </select>
          </div>
          <div className="sc-fac-filter-row">
            <label className="sc-field">Date souhaitée
              <input className="sc-input" type="date" min={toISODate(new Date())} value={availabilityDate}
                onChange={(e) => setAvailabilityDate(e.target.value)} />
            </label>
            <label className="sc-field">Début
              <input className="sc-input" type="time" min="08:00" max="20:00" step={1800} value={availabilityStart}
                onChange={(e) => setAvailabilityStart(e.target.value)} />
            </label>
            <label className="sc-field">Fin
              <input className="sc-input" type="time" min="08:00" max="20:00" step={1800} value={availabilityEnd}
                onChange={(e) => setAvailabilityEnd(e.target.value)} />
            </label>
            <label className="sc-field">Participants
              <input className="sc-input" type="number" min="1" step="1" value={attendees}
                onChange={(e) => setAttendees(e.target.value)} placeholder="Nombre" />
            </label>
          </div>
          <div className="sc-fac-pills" role="group" aria-label="Filtrer par type">
            <button type="button" className="sc-pill" aria-pressed={type === ''} onClick={() => setType('')}><I.Grid />Toutes</button>
            {Object.entries(FACILITY_TYPES).map(([value, t]) => (
              <button key={value} type="button" className="sc-pill" aria-pressed={type === value} onClick={() => setType(value)}>
                <TypeIcon type={value} />{t.label}
              </button>
            ))}
          </div>
        </div>

        <div className="sc-fac-toolbar">
          <p className="sc-fac-count" aria-live="polite">
            {loading ? 'Chargement des salles…' : <><strong>{sorted.length}</strong> {sorted.length > 1 ? 'salles trouvées' : 'salle trouvée'}</>}
          </p>
          <div className="sc-fac-toolbar-r">
            {isAdmin && (
              <label className="sc-switch">
                <input type="checkbox" checked={includeInactive} onChange={(e) => setIncludeInactive(e.target.checked)} />
                <i aria-hidden="true" />Afficher les salles désactivées
              </label>
            )}
            {hasFilters && <button type="button" className="sc-btn sc-ghost" onClick={resetFilters}><I.Reset />Réinitialiser</button>}
          </div>
        </div>

        {error && (
          <div className="sc-fac-alert" role="alert">
            <span>{error}</span>
            <button type="button" className="sc-btn sc-ghost" onClick={() => setReloadTick((t) => t + 1)}>Réessayer</button>
          </div>
        )}

        {loading && !facilities.length ? (
          <div className="sc-fac-grid" aria-busy="true">{Array.from({ length: 6 }, (_, i) => <div key={i} className="sc-fac-skel" />)}</div>
        ) : !error && sorted.length === 0 ? (
          <div className="sc-fac-empty">
            <span className="sc-empty-ico"><I.Search /></span>
            <h3>{hasFilters ? 'Aucune salle ne correspond à votre recherche' : 'Aucune salle pour le moment'}</h3>
            <p>{hasFilters ? 'Essayez d’autres mots-clés ou retirez certains filtres.'
              : isAdmin ? 'Commencez par ajouter la première salle du campus.' : 'Les salles apparaîtront ici dès leur ajout.'}</p>
            {hasFilters
              ? <button type="button" className="sc-btn sc-primary" onClick={resetFilters}><I.Reset />Réinitialiser les filtres</button>
              : isAdmin && <button type="button" className="sc-btn sc-primary" onClick={() => setFormTarget(null)}><I.Plus />Ajouter une salle</button>}
          </div>
        ) : (
          <div className="sc-fac-grid" style={{ opacity: loading ? 0.6 : 1, transition: 'opacity .15s' }}>
            {sorted.map((f) => (
              <FacilityCard key={f.id} facility={f} isAdmin={isAdmin} busy={busyId === f.id}
                onView={setViewTarget}
                onEdit={setFormTarget}
                onToggleActive={(fac) => (fac.is_active ? setConfirmTarget(fac) : setActive(fac, true))} />
            ))}
          </div>
        )}
      </main>

      {formTarget !== undefined && (
        <FacilityFormModal initial={formTarget} onClose={() => setFormTarget(undefined)} onSaved={handleSaved} />
      )}

      {viewTarget && <AvailabilityModal facility={viewTarget} isAuthenticated={!!user} onClose={() => setViewTarget(null)} />}

      {confirmTarget && (
        <Modal size="sc-sm" labelId="confirm-title" title="Désactiver cette salle ?"
          onClose={() => busyId === null && setConfirmTarget(null)}
          footer={<>
            <button type="button" className="sc-btn sc-ghost" onClick={() => setConfirmTarget(null)} disabled={busyId !== null}>Annuler</button>
            <button type="button" className="sc-btn sc-danger" onClick={() => setActive(confirmTarget, false)} disabled={busyId !== null}>
              {busyId !== null && <span className="sc-spin" aria-hidden="true" />}Désactiver
            </button>
          </>}>
          <p style={{ color: 'var(--sc-text-3)' }}>
            <strong style={{ color: 'var(--sc-text)' }}>{confirmTarget.name}</strong> ne sera plus proposée à la réservation.
            Son historique est conservé et vous pourrez la réactiver à tout moment.
          </p>
        </Modal>
      )}

      <Toasts items={toasts} onDismiss={dismiss} />
    </div>
  )
}
