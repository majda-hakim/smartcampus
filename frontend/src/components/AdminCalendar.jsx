/* eslint-disable react/prop-types -- données transmises depuis AdminPanel */
import { useMemo, useState } from 'react'
import { addDays, format, parseISO } from 'date-fns'
import { fr } from 'date-fns/locale'
import { STATUS } from './PageShell'

const toDateInput = (date) => format(date, 'yyyy-MM-dd')

export default function AdminCalendar({ bookings, facilities, closures }) {
  const [weekStart, setWeekStart] = useState(() => toDateInput(new Date()))
  const [facilityId, setFacilityId] = useState('')
  const [building, setBuilding] = useState('')
  const days = useMemo(() => Array.from({ length: 7 }, (_, index) => (
    format(addDays(parseISO(weekStart), index), 'yyyy-MM-dd')
  )), [weekStart])
  const filteredBookings = useMemo(() => bookings.filter((booking) => (
    (!facilityId || String(booking.facility_id) === facilityId)
    && (!building || booking.facility_location?.toLowerCase().includes(building.trim().toLowerCase()))
    && days.includes(booking.date)
  )), [bookings, building, days, facilityId])
  const filteredClosures = useMemo(() => closures.filter((closure) => (
    (!facilityId || !closure.facility_id || String(closure.facility_id) === facilityId)
    && days.some((date) => date >= closure.start_date && date <= closure.end_date)
  )), [closures, days, facilityId])

  return (
    <div className="sh-card-body sh-stack">
      <div className="sh-toolbar">
        <label className="sh-field">Semaine du
          <input className="sh-input" type="date" value={weekStart} onChange={(event) => setWeekStart(event.target.value)} />
        </label>
        <label className="sh-field">Salle
          <select className="sh-input" value={facilityId} onChange={(event) => setFacilityId(event.target.value)}>
            <option value="">Toutes les salles</option>
            {facilities.filter((facility) => facility.is_active).map((facility) => (
              <option key={facility.id} value={facility.id}>{facility.name}</option>
            ))}
          </select>
        </label>
        <label className="sh-field">Bâtiment / emplacement
          <input className="sh-input" value={building} onChange={(event) => setBuilding(event.target.value)}
            placeholder="Ex. : bâtiment A" />
        </label>
      </div>
      <div className="sh-toolbar">
        <button type="button" className="sh-btn sh-btn-ghost"
          onClick={() => setWeekStart(toDateInput(addDays(parseISO(weekStart), -7)))}>← Semaine précédente</button>
        <button type="button" className="sh-btn sh-btn-ghost"
          onClick={() => setWeekStart(toDateInput(addDays(parseISO(weekStart), 7)))}>Semaine suivante →</button>
      </div>
      <div className="sh-stack" aria-label="Planning hebdomadaire du campus">
        {days.map((date) => {
          const dayBookings = filteredBookings.filter((booking) => booking.date === date)
            .sort((a, b) => a.start_time.localeCompare(b.start_time))
          const dayClosures = filteredClosures.filter((closure) => date >= closure.start_date && date <= closure.end_date)
          return (
            <section key={date} className="sh-card">
              <div className="sh-card-head">
                <h3>{format(parseISO(date), 'EEEE d MMMM yyyy', { locale: fr })}</h3>
                <span className="sh-muted">{dayBookings.length} réservation(s)</span>
              </div>
              <div className="sh-card-body sh-stack">
                {dayClosures.map((closure) => (
                  <p className="sh-alert sh-alert-danger" key={`closure-${closure.id}`}>
                    Fermeture {closure.facility_name ? `— ${closure.facility_name}` : 'du campus'} : {closure.reason}
                  </p>
                ))}
                {dayBookings.map((booking) => (
                  <article key={booking.id} className="sh-toolbar" style={{ justifyContent: 'flex-start', borderBottom: '1px solid var(--sh-border, #e2e8f0)', paddingBottom: '.65rem' }}>
                    <strong>{booking.start_time}–{booking.end_time}</strong>
                    <span>{booking.facility_name} · {booking.facility_location}</span>
                    <span>{booking.user_name} ({booking.role})</span>
                    <span className="sh-badge">{STATUS[booking.status]?.label || booking.status}</span>
                  </article>
                ))}
                {!dayBookings.length && !dayClosures.length && <p className="sh-muted">Aucune activité planifiée.</p>}
              </div>
            </section>
          )
        })}
      </div>
    </div>
  )
}
