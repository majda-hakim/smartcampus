/**
 * Tableau de bord (utilisateur connecté).
 * Indicateurs calculés sur les données réelles :
 *  - /api/bookings -> { data, stats } (toutes les réservations pour un admin, les siennes sinon) ;
 *  - admin : /api/facilities?includeInactive=true et /api/auth/users pour le parc et les comptes.
 * Aucune donnée fictive : en cas d'erreur, un message et un bouton « Réessayer » s'affichent.
 */
import { useCallback, useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, useAuth } from '../context/AuthContext'
import PageShell, {
  EmptyState, Icon, Kpi, SkeletonRows, STATUS, StatusBadge, formatDate, hoursBetween,
} from '../components/PageShell'

const STATUS_ORDER = ['confirmed', 'pending', 'rejected', 'cancelled']
const ACTIVE_STATUSES = new Set(['confirmed', 'pending'])

function todayIso() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

function isUpcoming(b, today, nowTime) {
  return ACTIVE_STATUSES.has(b.status) && (b.date > today || (b.date === today && b.end_time > nowTime))
}

export default function DashboardPage() {
  const { user, isAdmin } = useAuth()
  const [state, setState] = useState({ loading: true, error: '', bookings: [], stats: null, facilities: null, users: null })
  const [filter, setFilter] = useState('all')
  const [search, setSearch] = useState('')

  const load = useCallback(async () => {
    setState((s) => ({ ...s, loading: true, error: '' }))
    try {
      const requests = [api.get('/bookings')]
      if (isAdmin) requests.push(api.get('/facilities', { params: { includeInactive: true } }), api.get('/auth/users'))
      const [bookingsRes, facilitiesRes, usersRes] = await Promise.all(requests)
      setState({
        loading: false,
        error: '',
        bookings: bookingsRes.data?.data || [],
        stats: bookingsRes.data?.stats || null,
        facilities: facilitiesRes ? facilitiesRes.data?.data || [] : null,
        users: usersRes ? usersRes.data?.data || [] : null,
      })
    } catch (err) {
      setState((s) => ({ ...s, loading: false, error: err.displayMessage || 'Impossible de charger le tableau de bord.' }))
    }
  }, [isAdmin])

  useEffect(() => { load() }, [load])

  const { bookings, stats, facilities, users } = state

  const insights = useMemo(() => {
    const today = todayIso()
    const now = new Date()
    const nowTime = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`
    const counts = { confirmed: 0, pending: 0, rejected: 0, cancelled: 0 }
    let activeHours = 0
    const perFacility = new Map()
    bookings.forEach((b) => {
      if (counts[b.status] !== undefined) counts[b.status] += 1
      if (ACTIVE_STATUSES.has(b.status)) {
        const h = hoursBetween(b.start_time, b.end_time)
        activeHours += h
        const entry = perFacility.get(b.facility_id) || { id: b.facility_id, name: b.facility_name, location: b.facility_location, count: 0, hours: 0 }
        entry.count += 1
        entry.hours += h
        perFacility.set(b.facility_id, entry)
      }
    })
    const decided = counts.confirmed + counts.rejected
    const upcoming = bookings
      .filter((b) => isUpcoming(b, today, nowTime))
      .sort((a, b) => (a.date + a.start_time).localeCompare(b.date + b.start_time))
    const top = [...perFacility.values()].sort((a, b) => b.count - a.count || b.hours - a.hours).slice(0, 5)
    return {
      counts,
      total: stats?.total ?? bookings.length,
      activeHours: Math.round(activeHours * 10) / 10,
      approvalRate: decided ? Math.round((counts.confirmed / decided) * 100) : null,
      upcoming,
      top,
      topMax: top[0]?.count || 1,
    }
  }, [bookings, stats])

  const fleet = useMemo(() => {
    if (!facilities) return null
    const active = facilities.filter((f) => f.is_active !== false)
    return {
      total: facilities.length,
      active: active.length,
      capacity: active.reduce((sum, f) => sum + (Number(f.capacity) || 0), 0),
    }
  }, [facilities])

  const people = useMemo(() => {
    if (!users) return null
    const byRole = { student: 0, teacher: 0, admin: 0 }
    users.forEach((u) => { if (byRole[u.role] !== undefined) byRole[u.role] += 1 })
    return { total: users.length, ...byRole }
  }, [users])

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    return bookings
      .filter((b) => filter === 'all' || b.status === filter)
      .filter((b) => !q || [b.facility_name, b.purpose, b.user_name, b.user_email]
        .some((v) => String(v || '').toLowerCase().includes(q)))
      .slice(0, 10)
  }, [bookings, filter, search])

  const pending = stats?.pending ?? insights.counts.pending

  return (
    <PageShell
      title={<>Bonjour, <span>{user?.name?.split(' ')[0]}</span></>}
      subtitle={isAdmin
        ? 'Vue d’ensemble du campus : réservations, validations en attente, parc de salles et comptes.'
        : 'Suivez vos réservations, leur statut et vos prochains créneaux.'}
      actions={(
        <>
          <button type="button" className="sh-btn sh-btn-ghost-light" onClick={load} disabled={state.loading}>
            <Icon.Refresh /> Actualiser
          </button>
          <Link to="/facilities" className="sh-btn sh-btn-gold"><Icon.Plus /> Nouvelle réservation</Link>
        </>
      )}
    >
      {state.error && (
        <div className="sh-alert sh-alert-danger sh-mb">
          <Icon.Alert /><span>{state.error}</span>
          <button type="button" className="sh-btn sh-btn-sm sh-btn-ghost" onClick={load}>Réessayer</button>
        </div>
      )}

      {isAdmin && pending > 0 && !state.loading && (
        <div className="sh-alert sh-alert-warning sh-mb">
          <Icon.Clock />
          <span><strong>{pending}</strong> réservation{pending > 1 ? 's' : ''} en attente de validation.</span>
          <Link to="/admin" className="sh-btn sh-btn-sm sh-btn-primary">Traiter</Link>
        </div>
      )}

      <section className="sh-kpi-grid" aria-label="Indicateurs de réservation">
        <Kpi icon={<Icon.Calendar />} label={isAdmin ? 'Réservations (campus)' : 'Mes réservations'}
          value={state.loading ? '…' : insights.total} hint={`${insights.activeHours} h actives réservées`} />
        <Kpi icon={<Icon.Clock />} label="À venir" tone="info"
          value={state.loading ? '…' : stats?.upcoming ?? insights.upcoming.length}
          hint={insights.upcoming[0] ? `Prochaine : ${formatDate(insights.upcoming[0].date)} ${insights.upcoming[0].start_time}` : 'Aucun créneau prévu'} />
        <Kpi icon={<Icon.Alert />} label="En attente" tone="gold" value={state.loading ? '…' : pending}
          hint={isAdmin ? 'À valider par l’administration' : 'En cours de validation'} />
        <Kpi icon={<Icon.Trend />} label="Taux d'approbation" tone="success"
          value={state.loading ? '…' : insights.approvalRate === null ? '—' : `${insights.approvalRate} %`}
          hint={`${insights.counts.confirmed} confirmée(s) / ${insights.counts.rejected} refusée(s)`} />
        {fleet && (
          <Kpi icon={<Icon.Building />} label="Parc de salles" tone="primary" value={`${fleet.active} / ${fleet.total}`}
            hint={`${fleet.capacity} places actives`} />
        )}
        {people && (
          <Kpi icon={<Icon.Users />} label="Comptes" tone="info" value={people.total}
            hint={`${people.student} étudiant(s) · ${people.teacher} enseignant(s) · ${people.admin} admin`} />
        )}
      </section>

      <div className="sh-grid-2">
        <section className="sh-card">
          <div className="sh-card-head"><h2>Répartition par statut</h2></div>
          <div className="sh-card-body">
            {state.loading ? <SkeletonRows rows={4} /> : (
              <ul className="sh-bars">
                {STATUS_ORDER.map((s) => {
                  const value = insights.counts[s]
                  const pct = insights.total ? Math.round((value / insights.total) * 100) : 0
                  return (
                    <li key={s}>
                      <div className="sh-bar-label"><StatusBadge status={s} /><span>{value} · {pct} %</span></div>
                      <div className="sh-progress" role="progressbar" aria-valuenow={pct} aria-valuemin={0} aria-valuemax={100}
                        aria-label={STATUS[s].label}>
                        <span className={`sh-progress-fill sh-fill-${s}`} style={{ width: `${pct}%` }} />
                      </div>
                    </li>
                  )
                })}
              </ul>
            )}
          </div>
        </section>

        <section className="sh-card">
          <div className="sh-card-head">
            <h2>Prochains créneaux</h2>
            <Link to="/bookings" className="sh-link">Tout voir <Icon.Arrow /></Link>
          </div>
          <div className="sh-card-body">
            {state.loading ? <SkeletonRows rows={3} /> : insights.upcoming.length === 0 ? (
              <EmptyState icon={<Icon.Calendar />} title="Aucune réservation à venir">
                <Link to="/facilities" className="sh-link">Réserver une salle</Link>
              </EmptyState>
            ) : (
              <ul className="sh-timeline">
                {insights.upcoming.slice(0, 5).map((b) => (
                  <li key={b.id}>
                    <span className="sh-date-chip">
                      <b>{formatDate(b.date, { day: '2-digit' })}</b>
                      {formatDate(b.date, { month: 'short' })}
                    </span>
                    <div className="sh-timeline-txt">
                      <strong>{b.facility_name}</strong>
                      <span className="sh-muted">{b.start_time} – {b.end_time}{isAdmin && b.user_name ? ` · ${b.user_name}` : ''}</span>
                    </div>
                    <StatusBadge status={b.status} />
                  </li>
                ))}
              </ul>
            )}
          </div>
        </section>
      </div>

      <section className="sh-card sh-mt">
        <div className="sh-card-head">
          <h2>{isAdmin ? 'Salles les plus demandées' : 'Vos salles les plus réservées'}</h2>
          <span className="sh-muted sh-small">Réservations confirmées ou en attente</span>
        </div>
        <div className="sh-card-body">
          {state.loading ? <SkeletonRows rows={3} /> : insights.top.length === 0 ? (
            <EmptyState icon={<Icon.Building />} title="Pas encore de données" />
          ) : (
            <ul className="sh-bars">
              {insights.top.map((f) => (
                <li key={f.id}>
                  <div className="sh-bar-label">
                    <span><strong>{f.name}</strong> <span className="sh-muted">· {f.location}</span></span>
                    <span>{f.count} résa · {Math.round(f.hours * 10) / 10} h</span>
                  </div>
                  <div className="sh-progress">
                    <span className="sh-progress-fill" style={{ width: `${Math.round((f.count / insights.topMax) * 100)}%` }} />
                  </div>
                </li>
              ))}
            </ul>
          )}
        </div>
      </section>

      <section className="sh-card sh-mt">
        <div className="sh-card-head sh-wrap">
          <h2>Réservations récentes</h2>
          <div className="sh-toolbar">
            <div className="sh-tabs" role="tablist" aria-label="Filtrer par statut">
              {['all', ...STATUS_ORDER].map((s) => (
                <button key={s} type="button" role="tab" aria-selected={filter === s}
                  className={`sh-tab${filter === s ? ' is-active' : ''}`} onClick={() => setFilter(s)}>
                  {s === 'all' ? 'Toutes' : STATUS[s].label}
                </button>
              ))}
            </div>
            <label className="sh-search">
              <Icon.Search />
              <input type="search" placeholder="Rechercher…" value={search} onChange={(e) => setSearch(e.target.value)}
                aria-label="Rechercher une réservation" />
            </label>
          </div>
        </div>
        {state.loading ? <div className="sh-card-body"><SkeletonRows rows={5} /></div> : filtered.length === 0 ? (
          <div className="sh-card-body"><EmptyState icon={<Icon.Search />} title="Aucune réservation ne correspond" /></div>
        ) : (
          <div className="sh-table-wrap">
            <table className="sh-table">
              <thead>
                <tr>
                  <th>Salle</th>
                  {isAdmin && <th>Demandeur</th>}
                  <th>Date</th>
                  <th>Créneau</th>
                  <th>Objet</th>
                  <th>Statut</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((b) => (
                  <tr key={b.id}>
                    <td data-label="Salle"><strong>{b.facility_name}</strong><span className="sh-cell-sub">{b.facility_location}</span></td>
                    {isAdmin && <td data-label="Demandeur">{b.user_name}<span className="sh-cell-sub">{b.user_email}</span></td>}
                    <td data-label="Date">{formatDate(b.date)}</td>
                    <td data-label="Créneau">{b.start_time} – {b.end_time}</td>
                    <td data-label="Objet" className="sh-cell-clip">{b.purpose || '—'}</td>
                    <td data-label="Statut"><StatusBadge status={b.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </PageShell>
  )
}
