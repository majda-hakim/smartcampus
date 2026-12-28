/**
 * Historique des réservations : route /bookings.
 *  - utilisateur : ses réservations ; modification et annulation tant qu'elles ne sont pas commencées ;
 *  - admin : toutes les réservations, annulation (la validation / le refus des demandes
 *    relève du module Administration).
 */
import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { format, parseISO } from 'date-fns'
import { fr } from 'date-fns/locale'
import { api, useAuth } from '../context/AuthContext'
import BookingLayout, { Dialog, Ico, StatusBadge, Toasts, useToasts } from './BookingLayout'

const css = `
.sc-hist-stats { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: .75rem; margin-bottom: 1rem; }
.sc-hist-stat { padding: 1rem 1.15rem; }
.sc-hist-stat strong { display: block; font-size: 1.6rem; font-weight: 800; line-height: 1.1; }
.sc-hist-stat span { color: var(--sc-muted); font-size: .84rem; }
.sc-hist-bar { display: flex; gap: .75rem; align-items: center; justify-content: space-between; flex-wrap: wrap; padding: 1rem; border-bottom: 1px solid var(--sc-border-soft); }
.sc-hist-pills { display: flex; gap: .4rem; flex-wrap: wrap; }
.sc-bk button.sc-pill { display: inline-flex; align-items: center; gap: .35rem; height: 34px; padding: 0 .8rem; border-radius: 999px; border: 1.5px solid var(--sc-border); background: var(--sc-surface); color: var(--sc-text-2); font: inherit; font-size: .83rem; font-weight: 550; cursor: pointer; }
.sc-bk button.sc-pill small { color: var(--sc-muted); font-weight: 500; }
.sc-bk button.sc-pill:hover { background: var(--sc-subtle); }
.sc-bk button.sc-pill[aria-pressed="true"] { background: var(--sc-accent-strong); border-color: var(--sc-accent-strong); color: #fff; }
.sc-bk button.sc-pill[aria-pressed="true"] small { color: rgba(255,255,255,.7); }
.sc-hist-search { position: relative; width: min(100%, 280px); }
.sc-hist-search svg { position: absolute; left: .8rem; top: 50%; transform: translateY(-50%); color: var(--sc-faint); pointer-events: none; }
.sc-bk .sc-hist-search input.sc-input { padding-left: 2.4rem; height: 40px; }
.sc-hist-table-wrap { overflow-x: auto; }
.sc-hist-table { width: 100%; border-collapse: collapse; font-size: .88rem; }
.sc-hist-table th { text-align: left; font-size: .75rem; font-weight: 650; text-transform: uppercase; letter-spacing: .04em; color: var(--sc-muted); padding: .75rem 1rem; background: var(--sc-subtle); border-bottom: 1px solid var(--sc-border-soft); white-space: nowrap; }
.sc-hist-table td { padding: .85rem 1rem; border-bottom: 1px solid var(--sc-neutral-bg); vertical-align: top; }
.sc-hist-table tr:last-child td { border-bottom: 0; }
.sc-hist-table tr.sc-past td { background: var(--sc-subtle); }
.sc-hist-table td small { display: block; color: var(--sc-muted); font-size: .78rem; }
.sc-hist-actions { display: flex; gap: .4rem; flex-wrap: wrap; justify-content: flex-end; }
.sc-hist-num { text-align: center; }
.sc-hist-purpose { max-width: 260px; }
@media (max-width: 760px) {
  .sc-hist-table thead { display: none; }
  .sc-hist-table, .sc-hist-table tbody, .sc-hist-table tr, .sc-hist-table td { display: block; width: 100%; }
  .sc-hist-table tr { padding: .8rem 1rem; border-bottom: 1px solid var(--sc-border-soft); }
  .sc-hist-table td { display: flex; justify-content: space-between; align-items: baseline; gap: 1rem; padding: .3rem 0; border: 0; text-align: right; max-width: none; }
  .sc-hist-table td[data-label]::before { content: attr(data-label); flex: none; font-size: .78rem; font-weight: 600; color: var(--sc-muted); text-align: left; }
  .sc-hist-table td > strong, .sc-hist-table td small { text-align: right; }
  .sc-hist-num { text-align: right; }
  .sc-hist-actions { justify-content: flex-end; width: 100%; padding-top: .3rem; }
}
.sc-hist-empty { text-align: center; padding: 3rem 1.5rem; display: grid; justify-items: center; gap: .6rem; }
.sc-hist-empty p { color: var(--sc-muted); max-width: 28rem; }
`

const FILTERS = [
  { value: 'all', label: 'Toutes' },
  { value: 'upcoming', label: 'À venir' },
  { value: 'confirmed', label: 'Confirmées' },
  { value: 'pending', label: 'En attente' },
  { value: 'cancelled', label: 'Annulées' },
  { value: 'rejected', label: 'Refusées' },
]

const ACTIVE = ['confirmed', 'pending']
const isStarted = (b) => new Date(`${b.date}T${b.start_time}`) <= new Date()
const isUpcoming = (b) => ACTIVE.includes(b.status) && !isStarted(b)

function matchesFilter(b, filter) {
  if (filter === 'all') return true
  if (filter === 'upcoming') return isUpcoming(b)
  return b.status === filter
}

const fmtDate = (d) => {
  try { return format(parseISO(d), 'EEE d MMM yyyy', { locale: fr }) } catch { return d }
}

export default function BookingHistory() {
  const { user, isAdmin } = useAuth()
  const navigate = useNavigate()
  const { toasts, notify, dismiss } = useToasts()

  const [bookings, setBookings] = useState([])
  const [waitlist, setWaitlist] = useState([])
  const [waitlistError, setWaitlistError] = useState('')
  const [stats, setStats] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [reloadTick, setReloadTick] = useState(0)

  const [filter, setFilter] = useState('all')
  const [search, setSearch] = useState('')

  const [cancelTarget, setCancelTarget] = useState(null)
  const [busyId, setBusyId] = useState(null)

  useEffect(() => { document.title = 'Réservations · SmartCampus' }, [])

  useEffect(() => {
    const controller = new AbortController()
    setLoading(true)
    setError('')
    api.get('/bookings', { signal: controller.signal })
      .then(({ data }) => {
        setBookings(data.data)
        setStats(data.stats)
      })
      .catch((err) => { if (err.code !== 'ERR_CANCELED') setError(err.displayMessage || 'Impossible de charger les réservations.') })
      .finally(() => { if (!controller.signal.aborted) setLoading(false) })
    api.get('/waitlist', { signal: controller.signal })
      .then(({ data }) => { setWaitlist(data.data || []); setWaitlistError('') })
      .catch((err) => {
        if (err.code !== 'ERR_CANCELED') setWaitlistError(err.displayMessage || 'Impossible de charger la liste d’attente.')
      })
    return () => controller.abort()
  }, [reloadTick])

  const counts = useMemo(() => Object.fromEntries(
    FILTERS.map((f) => [f.value, bookings.filter((b) => matchesFilter(b, f.value)).length])), [bookings])

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    return bookings.filter((b) => matchesFilter(b, filter) && (!q
      || b.facility_name?.toLowerCase().includes(q)
      || b.facility_location?.toLowerCase().includes(q)
      || b.purpose?.toLowerCase().includes(q)
      || (isAdmin && (b.user_name?.toLowerCase().includes(q) || b.user_email?.toLowerCase().includes(q)))))
  }, [bookings, filter, search, isAdmin])

  const canEdit = (b) => ACTIVE.includes(b.status) && !isStarted(b) && (isAdmin || b.user_id === user?.id)
  const canCancel = (b) => ACTIVE.includes(b.status) && (isAdmin || !isStarted(b))

  /** Applique une action, remplace la ligne et recharge les statistiques. */
  const run = async (booking, request, successMessage) => {
    setBusyId(booking.id)
    try {
      const { data } = await request()
      setBookings((list) => list.map((b) => (b.id === booking.id ? data.data : b)))
      notify(successMessage)
      setReloadTick((t) => t + 1)
      return true
    } catch (err) {
      notify(err.displayMessage || 'Opération impossible.', 'error')
      return false
    } finally {
      setBusyId(null)
    }
  }

  const confirmCancel = async () => {
    const b = cancelTarget
    await run(b, () => api.delete(`/bookings/${b.id}`), `La réservation de « ${b.facility_name} » a été annulée.`)
    setCancelTarget(null)
  }

  const confirmWaitlist = async (entry) => {
    setBusyId(`w-${entry.id}`)
    try {
      await api.post(`/waitlist/${entry.id}/confirm`)
      notify(`La réservation de « ${entry.facility_name} » est confirmée.`)
      setReloadTick((tick) => tick + 1)
    } catch (err) {
      notify(err.displayMessage || 'Impossible de confirmer la proposition.', 'error')
    } finally {
      setBusyId(null)
    }
  }

  const cancelWaitlist = async (entry) => {
    setBusyId(`w-${entry.id}`)
    try {
      await api.delete(`/waitlist/${entry.id}`)
      setWaitlist((items) => items.filter((item) => item.id !== entry.id))
      notify('Votre inscription sur la liste d’attente a été annulée.')
    } catch (err) {
      notify(err.displayMessage || 'Impossible d’annuler cette inscription.', 'error')
    } finally {
      setBusyId(null)
    }
  }

  const downloadCalendar = async () => {
    setBusyId('calendar')
    try {
      const { data } = await api.get('/bookings/calendar.ics', { responseType: 'blob' })
      const url = URL.createObjectURL(data)
      const link = document.createElement('a')
      link.href = url
      link.download = 'smartcampus-bookings.ics'
      document.body.appendChild(link)
      link.click()
      link.remove()
      window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch (err) {
      notify(err.displayMessage || 'Impossible d’exporter le calendrier.', 'error')
    } finally {
      setBusyId(null)
    }
  }

  const activeWaitlist = waitlist.filter((entry) => ['waiting', 'offered'].includes(entry.status))
  const showInitialLoading = loading && !bookings.length && !error

  return (
    <BookingLayout
      title={isAdmin ? <>Toutes les <span>réservations</span></> : <>Mes <span>réservations</span></>}
      subtitle={isAdmin
        ? 'Suivez l\'ensemble des réservations du campus et annulez-les si nécessaire.'
        : 'Retrouvez vos réservations, modifiez-les ou annulez-les avant leur début.'}
      actions={<>
        <button type="button" className="sc-btn sc-ghost" onClick={downloadCalendar} disabled={busyId === 'calendar'}>
          <Ico.Calendar />{busyId === 'calendar' ? 'Export…' : 'Exporter calendrier'}
        </button>
        <Link to="/facilities" className="sc-btn sc-gold"><Ico.Plus />Nouvelle réservation</Link>
      </>}>
      <style>{css}</style>

      {stats && (
        <div className="sc-hist-stats">
          <div className="sc-card sc-hist-stat"><strong>{stats.total}</strong><span>réservations au total</span></div>
          <div className="sc-card sc-hist-stat"><strong style={{ color: 'var(--sc-primary)' }}>{stats.upcoming}</strong><span>à venir</span></div>
          <div className="sc-card sc-hist-stat"><strong style={{ color: 'var(--sc-success-text)' }}>{stats.confirmed}</strong><span>confirmées</span></div>
          <div className="sc-card sc-hist-stat"><strong style={{ color: 'var(--sc-warning-text)' }}>{stats.pending}</strong><span>en attente</span></div>
          <div className="sc-card sc-hist-stat"><strong style={{ color: 'var(--sc-muted)' }}>{stats.cancelled + stats.rejected}</strong><span>annulées ou refusées</span></div>
        </div>
      )}

      {waitlistError && <div className="sc-alert" role="alert">{waitlistError}</div>}
      {activeWaitlist.length > 0 && (
        <section className="sc-card sc-card-body" style={{ display: 'grid', gap: '.8rem', marginBottom: '1rem' }}>
          <h2>Liste d’attente</h2>
          {activeWaitlist.map((entry) => (
            <div key={entry.id} className="sc-alert sc-info" style={{ justifyContent: 'space-between', gap: '1rem' }}>
              <span>
                <strong>{entry.facility_name}</strong> · {fmtDate(entry.date)} · {entry.start_time}–{entry.end_time}
                {' '}· {entry.status === 'offered' ? `Proposition jusqu’au ${format(parseISO(entry.offer_expires_at), 'HH:mm')}` : 'En attente'}
                {' '}· priorité {entry.priority_level}
              </span>
              <span style={{ display: 'flex', gap: '.5rem', flexWrap: 'wrap' }}>
                {entry.status === 'offered' && (
                  <button type="button" className="sc-btn sc-primary sc-sm" disabled={busyId === `w-${entry.id}`}
                    onClick={() => confirmWaitlist(entry)}>Confirmer</button>
                )}
                <button type="button" className="sc-btn sc-ghost sc-sm" disabled={busyId === `w-${entry.id}`}
                  onClick={() => cancelWaitlist(entry)}>Quitter</button>
              </span>
            </div>
          ))}
        </section>
      )}

      <div className="sc-card">
        <div className="sc-hist-bar">
          <div className="sc-hist-pills" role="group" aria-label="Filtrer par statut">
            {FILTERS.map((f) => (
              <button key={f.value} type="button" className="sc-pill" aria-pressed={filter === f.value} onClick={() => setFilter(f.value)}>
                {f.label} <small>{counts[f.value]}</small>
              </button>
            ))}
          </div>
          <div className="sc-hist-search">
            <Ico.Search />
            <input className="sc-input" type="search" value={search} onChange={(e) => setSearch(e.target.value)}
              placeholder={isAdmin ? 'Salle, objet, utilisateur…' : 'Salle, objet…'} aria-label="Rechercher une réservation" />
          </div>
        </div>

        {error && (
          <div style={{ padding: '1rem' }}>
            <div className="sc-alert" role="alert" style={{ justifyContent: 'space-between', alignItems: 'center' }}>
              <span>{error}</span>
              <button type="button" className="sc-btn sc-ghost sc-sm" onClick={() => setReloadTick((t) => t + 1)}>Réessayer</button>
            </div>
          </div>
        )}

        {showInitialLoading ? (
          <p className="sc-muted" role="status" style={{ padding: '2rem 1rem', textAlign: 'center' }}>Chargement des réservations…</p>
        ) : !error && bookings.length === 0 ? (
          <div className="sc-hist-empty">
            <Ico.Calendar width={36} height={36} style={{ color: 'var(--sc-primary)' }} />
            <h3>{isAdmin ? 'Aucune réservation sur le campus' : 'Vous n\'avez encore aucune réservation'}</h3>
            <p>Parcourez les salles, choisissez un créneau libre et réservez en quelques clics.</p>
            <Link to="/facilities" className="sc-btn sc-primary">Parcourir les salles</Link>
          </div>
        ) : !error && filtered.length === 0 ? (
          <p className="sc-muted" style={{ padding: '2rem 1rem', textAlign: 'center' }}>Aucune réservation ne correspond à votre recherche.</p>
        ) : !error && (
          <div className="sc-hist-table-wrap">
            <table className="sc-hist-table">
              <thead>
                <tr>
                  {isAdmin && <th scope="col">Utilisateur</th>}
                  <th scope="col">Salle</th>
                  <th scope="col">Date</th>
                  <th scope="col">Horaire</th>
                  <th scope="col">Participants</th>
                  <th scope="col">Objet</th>
                  <th scope="col">Statut</th>
                  <th scope="col"><span style={{ position: 'absolute', left: -9999 }}>Actions</span></th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((b) => {
                  const busy = busyId === b.id
                  return (
                    <tr key={b.id} className={isStarted(b) ? 'sc-past' : undefined}>
                      {isAdmin && <td data-label="Utilisateur">{b.user_name}<small>{b.user_email}</small></td>}
                      <td data-label="Salle"><strong>{b.facility_name}</strong><small>{b.facility_location}</small></td>
                      <td data-label="Date" style={{ whiteSpace: 'nowrap' }}>{fmtDate(b.date)}</td>
                      <td data-label="Horaire" style={{ whiteSpace: 'nowrap' }}>{b.start_time} – {b.end_time}</td>
                      <td data-label="Participants" className="sc-hist-num">{b.attendees ?? '–'}</td>
                      <td data-label="Objet" className="sc-hist-purpose">
                        {b.purpose || <span className="sc-muted">–</span>}
                        {b.admin_notes && <small>Note : {b.admin_notes}</small>}
                      </td>
                      <td data-label="Statut"><StatusBadge status={b.status} /></td>
                      <td>
                        <div className="sc-hist-actions">
                          {canEdit(b) && (
                            <button type="button" className="sc-btn sc-ghost sc-sm" disabled={busy}
                              onClick={() => navigate(`/book/${b.facility_id}?reservation=${b.id}`)}>
                              <Ico.Edit />Modifier
                            </button>
                          )}
                          {canCancel(b) && (
                            <button type="button" className="sc-btn sc-danger-ghost sc-sm" disabled={busy}
                              onClick={() => setCancelTarget(b)}>
                              <Ico.Ban />Annuler
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {!error && bookings.length > 0 && (
        <p className="sc-muted" style={{ marginTop: '.75rem', fontSize: '.82rem' }}>
          {filtered.length} réservation{filtered.length > 1 ? 's' : ''} affichée{filtered.length > 1 ? 's' : ''} sur {bookings.length}
        </p>
      )}

      {cancelTarget && (
        <Dialog title="Annuler cette réservation ?" labelId="cancel-title"
          onClose={() => busyId === null && setCancelTarget(null)}
          footer={<>
            <button type="button" className="sc-btn sc-ghost" onClick={() => setCancelTarget(null)} disabled={busyId !== null}>Garder</button>
            <button type="button" className="sc-btn sc-danger" onClick={confirmCancel} disabled={busyId !== null}>
              {busyId !== null && <span className="sc-spin" aria-hidden="true" />}Annuler la réservation
            </button>
          </>}>
          <p>
            <strong style={{ color: 'var(--sc-text)' }}>{cancelTarget.facility_name}</strong>, {fmtDate(cancelTarget.date)},{' '}
            {cancelTarget.start_time} – {cancelTarget.end_time}.
          </p>
          <p>Le créneau sera libéré pour les autres utilisateurs. Cette action est définitive.</p>
        </Dialog>
      )}

      <Toasts items={toasts} onDismiss={dismiss} />
    </BookingLayout>
  )
}
