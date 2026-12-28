/* eslint-disable react/prop-types -- pas de paquet prop-types dans le projet */
import { useCallback, useEffect, useState } from 'react'
import { api } from '../context/AuthContext'

const STATUS = {
  available: { label: 'Libre',      cls: 'sc-free' },
  confirmed: { label: 'Réservé',    cls: 'sc-booked' },
  pending:   { label: 'En attente', cls: 'sc-pending' },
  past:      { label: 'Passé',      cls: 'sc-past' },
  closed:    { label: 'Fermé',       cls: 'sc-past' },
}

const PERIODS = [
  { id: 'morning',   label: 'Matin',      test: (h) => h < 12 },
  { id: 'afternoon', label: 'Après-midi', test: (h) => h >= 12 && h < 18 },
  { id: 'evening',   label: 'Soirée',     test: (h) => h >= 18 },
]

const STYLE_ID = 'sc-availability-grid-styles'
const css = `
.sc-avail { color: var(--sc-text); text-align: left; font-family: var(--sc-font); }
.sc-avail-summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: .6rem; margin-bottom: 1rem; }
.sc-avail-stat { padding: .7rem .85rem; border-radius: 12px; border: 1px solid var(--sc-border-soft); background: var(--sc-surface); }
.sc-avail-stat strong { display: block; font-size: 1.25rem; font-weight: 750; line-height: 1.1; }
.sc-avail-stat span { font-size: .76rem; color: var(--sc-muted); }
.sc-avail-stat.sc-free strong { color: var(--sc-success-text); }
.sc-avail-stat.sc-booked strong { color: var(--sc-danger-text); }
.sc-avail-bar { height: 6px; border-radius: 6px; background: var(--sc-border-soft); overflow: hidden; display: flex; margin: -.35rem 0 1rem; }
.sc-avail-bar i { display: block; height: 100%; }
.sc-avail-legend { display: flex; flex-wrap: wrap; gap: .4rem 1rem; font-size: .78rem; color: var(--sc-text-3); margin-bottom: .6rem; }
.sc-avail-legend span { display: inline-flex; align-items: center; gap: .4rem; }
.sc-avail-legend i { width: 12px; height: 12px; border-radius: 4px; border: 1.5px solid; }
.sc-avail-hint { margin: 0 0 .9rem; font-size: .8rem; color: var(--sc-muted); }
.sc-avail-hint b { color: var(--sc-primary); font-weight: 600; }
.sc-avail-period { margin-bottom: 1rem; }
.sc-avail-period h4 { margin: 0 0 .5rem; font-size: .74rem; font-weight: 700; letter-spacing: .06em; text-transform: uppercase; color: var(--sc-muted); }
.sc-avail-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(78px, 1fr)); gap: .45rem; }
.sc-avail button.sc-slot {
  display: flex; flex-direction: column; align-items: center; gap: 1px; padding: .5rem .25rem; margin: 0;
  border-radius: 10px; border: 1.5px solid; font: inherit; cursor: pointer; line-height: 1.2;
  transition: transform .1s, box-shadow .15s, background .15s, border-color .15s;
}
.sc-avail button.sc-slot b { font-size: .86rem; font-weight: 650; }
.sc-avail button.sc-slot small { font-size: .66rem; font-weight: 500; opacity: .85; }
.sc-slot.sc-free, .sc-avail-legend i.sc-free { background: var(--sc-success-bg); border-color: var(--sc-success-bd); color: var(--sc-success-text); }
.sc-avail button.sc-slot.sc-free:hover { border-color: var(--sc-success); box-shadow: 0 4px 12px -6px rgba(22,163,74,.5); transform: translateY(-1px); }
.sc-slot.sc-booked, .sc-avail-legend i.sc-booked { background: var(--sc-danger-bg); border-color: var(--sc-danger-bd); color: var(--sc-danger-text); }
.sc-slot.sc-pending, .sc-avail-legend i.sc-pending { background: var(--sc-warning-bg); border-color: var(--sc-warning-bd); color: var(--sc-warning-text); }
.sc-slot.sc-past, .sc-avail-legend i.sc-past { background: var(--sc-subtle); border-color: var(--sc-border); color: var(--sc-faint); }
.sc-avail-legend i.sc-selected { background: var(--sc-primary); border-color: var(--sc-primary); }
.sc-avail button.sc-slot:disabled { cursor: not-allowed; }
.sc-avail button.sc-slot.sc-range { background: color-mix(in srgb, var(--sc-primary) 16%, var(--sc-surface)); border-color: var(--sc-info-bd); color: var(--sc-info-text); }
.sc-avail button.sc-slot.sc-selected { background: var(--sc-primary); border-color: var(--sc-primary); color: #fff; box-shadow: 0 6px 16px -6px rgba(33,82,217,.7); }
.sc-avail button.sc-slot:focus-visible { outline: 3px solid rgba(33,82,217,.35); outline-offset: 2px; }
.sc-avail-selection { display: flex; align-items: center; justify-content: space-between; gap: .75rem; flex-wrap: wrap;
  padding: .7rem .9rem; border-radius: 12px; background: var(--sc-primary-soft); border: 1px solid var(--sc-info-bd); color: var(--sc-info-text); font-size: .88rem; margin-bottom: 1rem; }
.sc-avail button.sc-avail-link { border: 0; background: none; padding: 0; color: var(--sc-primary); font: inherit; font-weight: 600; cursor: pointer; }
.sc-avail button.sc-avail-link:hover { text-decoration: underline; }
.sc-avail-state { padding: 1.5rem; border-radius: 14px; text-align: center; color: var(--sc-muted); font-size: .9rem; background: var(--sc-subtle); border: 1px dashed var(--sc-border); }
.sc-avail-state.sc-error { color: var(--sc-danger-text); background: var(--sc-danger-bg); border-color: var(--sc-danger-bd); }
.sc-avail-skel { height: 46px; border-radius: 10px; background: linear-gradient(90deg, var(--sc-border-soft) 25%, var(--sc-subtle) 50%, var(--sc-border-soft) 75%); background-size: 200% 100%; animation: sc-skel 1.2s infinite; }
@keyframes sc-skel { from { background-position: 200% 0; } to { background-position: -200% 0; } }
@media (max-width: 480px) { .sc-avail-grid { grid-template-columns: repeat(auto-fill, minmax(66px, 1fr)); } .sc-avail-stat strong { font-size: 1.05rem; } }
@media (prefers-reduced-motion: reduce) { .sc-avail-skel { animation: none; } }
`

function useGridStyles() {
  useEffect(() => {
    if (document.getElementById(STYLE_ID)) return
    const el = document.createElement('style')
    el.id = STYLE_ID
    el.textContent = css
    document.head.appendChild(el)
  }, [])
}

/**
 * Grille des créneaux de 30 minutes d'une salle pour une date.
 *
 * @param facilityId   identifiant de la salle
 * @param date         date au format yyyy-MM-dd
 * @param onSelectSlot (optionnel) appelé avec { start, end } (ou null) ; active la sélection
 * @param startTime    début de la grille (HH:mm, défaut 08:00)
 * @param endTime        fin de la grille (HH:mm, défaut 20:00)
 * @param refreshKey   changer cette valeur force le rechargement
 */
export default function AvailabilityGrid({ facilityId, date, onSelectSlot, startTime = '08:00', endTime = '20:00', refreshKey }) {
  useGridStyles()

  const [slots, setSlots] = useState([])
  const [summary, setSummary] = useState(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [rangeStart, setRangeStart] = useState(null)
  const [rangeEnd, setRangeEnd] = useState(null)
  const [reloadTick, setReloadTick] = useState(0)

  const selectable = typeof onSelectSlot === 'function'

  const fetchSlots = useCallback(async (signal) => {
    if (!facilityId || !date) return
    setLoading(true)
    setError('')
    try {
      const { data } = await api.get('/availability', {
        params: { facility_id: facilityId, date, start_time: startTime, end_time: endTime },
        signal,
      })
      setSlots(data.data.slots)
      setSummary(data.data.summary)
    } catch (err) {
      if (err.code === 'ERR_CANCELED') return
      setError(err.displayMessage || 'Impossible de charger les disponibilités.')
    } finally {
      if (!signal?.aborted) setLoading(false)
    }
  }, [facilityId, date, startTime, endTime])

  useEffect(() => {
    const controller = new AbortController()
    fetchSlots(controller.signal)
    return () => controller.abort()
  }, [fetchSlots, refreshKey, reloadTick])

  // Nouvelle salle ou nouvelle date : la sélection précédente n'a plus de sens.
  useEffect(() => {
    setRangeStart(null)
    setRangeEnd(null)
  }, [facilityId, date])

  const emit = (value) => { if (selectable) onSelectSlot(value) }

  const clearSelection = () => {
    setRangeStart(null)
    setRangeEnd(null)
    emit(null)
  }

  const handleSlotClick = (slot) => {
    if (!selectable || slot.status !== 'available') return

    // Premier clic, ou nouvelle sélection après une plage complète
    if (!rangeStart || rangeEnd) {
      setRangeStart(slot)
      setRangeEnd(null)
      emit({ start: slot.start, end: slot.end })
      return
    }
    if (slot.start === rangeStart.start) {
      emit({ start: slot.start, end: slot.end })
      return
    }

    const [first, last] = slot.start < rangeStart.start ? [slot, rangeStart] : [rangeStart, slot]
    const allFree = slots
      .filter((s) => s.start >= first.start && s.start <= last.start)
      .every((s) => s.status === 'available')

    if (!allFree) {
      // Un créneau occupé dans la plage : on repart de ce créneau
      setRangeStart(slot)
      setRangeEnd(null)
      emit({ start: slot.start, end: slot.end })
      return
    }

    setRangeStart(first)
    setRangeEnd(last)
    emit({ start: first.start, end: last.end })
  }

  const isSelected = (s) => (rangeStart && s.start === rangeStart.start) || (rangeEnd && s.start === rangeEnd.start)
  const isInRange = (s) => rangeStart && rangeEnd && s.start > rangeStart.start && s.start < rangeEnd.start

  if (loading && !slots.length) {
    return (
      <div className="sc-avail" aria-busy="true" aria-live="polite">
        <div className="sc-avail-grid">{Array.from({ length: 12 }, (_, i) => <div key={i} className="sc-avail-skel" />)}</div>
      </div>
    )
  }

  if (error) {
    return (
      <div className="sc-avail">
        <div className="sc-avail-state sc-error" role="alert">
          {error}{' '}
          <button type="button" className="sc-avail-link" onClick={() => setReloadTick((t) => t + 1)}>Réessayer</button>
        </div>
      </div>
    )
  }

  if (!slots.length) {
    return <div className="sc-avail"><div className="sc-avail-state">Aucun créneau pour cette date.</div></div>
  }

  const total = summary?.total || slots.length
  const pct = (n) => `${((n || 0) / total) * 100}%`
  const selectionEnd = rangeEnd ? rangeEnd.end : rangeStart?.end

  const renderSlot = (slot) => {
    const info = STATUS[slot.status] || STATUS.available
    const free = slot.status === 'available'
    const selected = isSelected(slot)
    const inRange = isInRange(slot)
    return (
      <button
        key={slot.start}
        type="button"
        className={`sc-slot ${info.cls}${selected ? ' sc-selected' : ''}${inRange ? ' sc-range' : ''}`}
        onClick={() => handleSlotClick(slot)}
        disabled={!free || !selectable}
        aria-pressed={selectable && free ? !!(selected || inRange) : undefined}
        aria-label={`${slot.start} – ${slot.end} : ${info.label}`}
        title={`${slot.start} – ${slot.end} · ${info.label}`}
      >
        <b>{slot.start}</b>
        <small>{selected ? 'Choisi' : info.label}</small>
      </button>
    )
  }

  return (
    <div className="sc-avail" aria-busy={loading}>
      {summary && (
        <>
          <div className="sc-avail-summary">
            <div className="sc-avail-stat sc-free"><strong>{summary.available}</strong><span>créneaux libres</span></div>
            <div className="sc-avail-stat sc-booked"><strong>{summary.booked}</strong><span>réservés / en attente</span></div>
            <div className="sc-avail-stat"><strong>{Math.round(((summary.available || 0) / total) * 100)}%</strong><span>de disponibilité</span></div>
          </div>
          <div className="sc-avail-bar" aria-hidden="true">
            <i style={{ width: pct(summary.available), background: 'var(--sc-success)' }} />
            <i style={{ width: pct(summary.confirmed), background: 'var(--sc-danger)' }} />
            <i style={{ width: pct(summary.pending), background: 'var(--sc-warning)' }} />
          </div>
        </>
      )}

      <div className="sc-avail-legend">
        <span><i className="sc-free" />Libre</span>
        <span><i className="sc-booked" />Réservé</span>
        <span><i className="sc-pending" />En attente</span>
        <span><i className="sc-past" />Passé</span>
        {selectable && <span><i className="sc-selected" />Sélection</span>}
      </div>

      {selectable && (
        rangeStart ? (
          <div className="sc-avail-selection" aria-live="polite">
            <span>Créneau choisi : <strong>{rangeStart.start} – {selectionEnd}</strong>
              {!rangeEnd && <> · <b style={{ fontWeight: 500 }}>cliquez un autre créneau pour étendre la plage</b></>}
            </span>
            <button type="button" className="sc-avail-link" onClick={clearSelection}>Effacer</button>
          </div>
        ) : (
          <p className="sc-avail-hint">Cliquez sur un créneau libre, puis sur un second pour <b>sélectionner une plage</b>.</p>
        )
      )}

      {PERIODS.map((period) => {
        const items = slots.filter((s) => period.test(parseInt(s.start, 10)))
        if (!items.length) return null
        return (
          <section key={period.id} className="sc-avail-period">
            <h4>{period.label} · {items[0].start} – {items[items.length - 1].end}</h4>
            <div className="sc-avail-grid">{items.map(renderSlot)}</div>
          </section>
        )
      })}
    </div>
  )
}
