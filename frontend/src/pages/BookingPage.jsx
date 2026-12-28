/* eslint-disable react/prop-types -- pas de paquet prop-types dans le projet */
/**
 * Page de réservation d'une salle : /book/:facilityId
 *  - création : le créneau choisi sur la page Salles arrive dans location.state { date, start, end } ;
 *  - modification : /book/:facilityId?reservation=<id> (lien « Modifier » de l'historique).
 */
import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { format, parseISO } from 'date-fns'
import { fr } from 'date-fns/locale'
import { api, useAuth } from '../context/AuthContext'
import BookingForm from '../components/BookingForm'
import BookingLayout, { Ico, StatusBadge } from '../components/BookingLayout'
import { TypeIcon, typeInfo } from '../components/FacilityCard'

const isStarted = (b) => new Date(`${b.date}T${b.start_time}`) <= new Date()

export default function BookingPage() {
  const { facilityId } = useParams()
  const [searchParams] = useSearchParams()
  const editId = searchParams.get('reservation')
  const location = useLocation()
  const navigate = useNavigate()
  const { isAdmin } = useAuth()

  const [facility, setFacility] = useState(null)
  const [booking, setBooking] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [result, setResult] = useState(null)
  const [formKey, setFormKey] = useState(0)

  const editing = !!editId

  useEffect(() => {
    document.title = `${editing ? 'Modifier la réservation' : 'Réserver'} · SmartCampus`
  }, [editing])

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    setLoading(true)
    setError('')
    setResult(null)

    Promise.all([
      api.get(`/facilities/${facilityId}`, { signal }),
      editId ? api.get(`/bookings/${editId}`, { signal }) : Promise.resolve(null),
    ])
      .then(([facilityRes, bookingRes]) => {
        const f = facilityRes.data.data
        const b = bookingRes?.data.data || null
        if (b && b.facility_id !== f.id) {
          setError('Cette réservation ne concerne pas cette salle.')
          return
        }
        setFacility(f)
        setBooking(b)
      })
      .catch((err) => {
        if (err.code === 'ERR_CANCELED') return
        const status = err.response?.status
        if (status === 404 || status === 400) {
          setError(editId ? 'Salle ou réservation introuvable.' : 'Cette salle est introuvable ou n\'est plus disponible.')
        } else {
          setError(err.displayMessage || 'Impossible de charger la salle.')
        }
      })
      .finally(() => { if (!signal.aborted) setLoading(false) })

    return () => controller.abort()
  }, [facilityId, editId])

  const bookAgain = () => {
    setResult(null)
    setFormKey((k) => k + 1)
    if (editing) navigate(`/book/${facilityId}`, { replace: true })
  }

  // Raison pour laquelle le formulaire ne peut pas être affiché
  let blocked = ''
  if (facility && !facility.is_active) {
    blocked = 'Cette salle est désactivée : elle ne peut pas être réservée pour le moment.'
  } else if (booking && !['confirmed', 'pending'].includes(booking.status)) {
    blocked = 'Cette réservation est annulée ou refusée : elle ne peut plus être modifiée.'
  } else if (booking && !isAdmin && isStarted(booking)) {
    blocked = 'Cette réservation a déjà commencé : elle ne peut plus être modifiée.'
  }

  const title = editing
    ? <>Modifier la <span>réservation</span></>
    : <>Réserver <span>{facility ? facility.name : 'une salle'}</span></>
  const subtitle = editing
    ? 'Changez la date, l\'horaire, le nombre de participants ou l\'objet de votre réservation.'
    : 'Choisissez un créneau libre dans la grille, puis complétez les détails de votre réservation.'

  return (
    <BookingLayout title={title} subtitle={subtitle}
      actions={<Link to={editing ? '/bookings' : '/facilities'} className="sc-btn sc-ghost">
        <Ico.Back />{editing ? 'Mes réservations' : 'Retour aux salles'}
      </Link>}>

      {loading ? (
        <div className="sc-card sc-card-body sc-muted" role="status" aria-live="polite">Chargement…</div>
      ) : error ? (
        <div className="sc-card sc-card-body" style={{ display: 'grid', gap: '1rem', justifyItems: 'start' }}>
          <div className="sc-alert" role="alert"><Ico.Alert />{error}</div>
          <Link to="/facilities" className="sc-btn sc-ghost"><Ico.Back />Retour aux salles</Link>
        </div>
      ) : (
        <div className="sc-split">
          <FacilitySummary facility={facility} booking={booking} />

          <div style={{ minWidth: 0 }}>
            {result ? (
              <SuccessCard result={result} editing={editing} onBookAgain={bookAgain} />
            ) : blocked ? (
              <div className="sc-card sc-card-body" style={{ display: 'grid', gap: '1rem', justifyItems: 'start' }}>
                <div className="sc-alert sc-warn" role="alert"><Ico.Alert />{blocked}</div>
                <Link to="/bookings" className="sc-btn sc-ghost"><Ico.List />Voir mes réservations</Link>
              </div>
            ) : (
              <BookingForm key={formKey} facility={facility} booking={booking}
                initial={editing ? undefined : location.state}
                onSuccess={setResult}
                onCancel={editing ? () => navigate('/bookings') : undefined} />
            )}
          </div>
        </div>
      )}
    </BookingLayout>
  )
}

function FacilitySummary({ facility, booking }) {
  const info = typeInfo(facility.facility_type)
  return (
    <aside className="sc-card sc-card-body" style={{ display: 'grid', gap: '1rem' }}>
      <div style={{ display: 'flex', gap: '.9rem', alignItems: 'center' }}>
        <span style={{ flex: 'none', width: 52, height: 52, borderRadius: 14, display: 'grid', placeItems: 'center',
          background: info.bg, color: info.color }}>
          <TypeIcon type={facility.facility_type} width={26} height={26} />
        </span>
        <div style={{ minWidth: 0 }}>
          <h2>{facility.name}</h2>
          <p className="sc-muted" style={{ fontSize: '.86rem' }}>{info.label}</p>
        </div>
      </div>

      <div style={{ display: 'grid', gap: '.45rem', fontSize: '.9rem', color: 'var(--sc-text-2)' }}>
        <span style={{ display: 'flex', gap: '.5rem', alignItems: 'center' }}><Ico.Pin />{facility.location}</span>
        <span style={{ display: 'flex', gap: '.5rem', alignItems: 'center' }}><Ico.Users />{facility.capacity} places</span>
        {facility.requires_approval && (
          <span style={{ display: 'flex', gap: '.5rem', alignItems: 'center', color: 'var(--sc-warning-text)' }}>
            <Ico.Shield />Réservation soumise à validation
          </span>
        )}
      </div>

      {facility.description && <p style={{ color: 'var(--sc-text-3)', fontSize: '.9rem' }}>{facility.description}</p>}

      {facility.amenities?.length > 0 && (
        <div className="sc-tags">{facility.amenities.map((a) => <span key={a} className="sc-tag">{a}</span>)}</div>
      )}

      {booking && (
        <div style={{ borderTop: '1px solid var(--sc-border-soft)', paddingTop: '1rem', display: 'grid', gap: '.4rem', fontSize: '.88rem' }}>
          <strong>Réservation actuelle n°{booking.id}</strong>
          <span>{format(parseISO(booking.date), 'EEEE d MMMM yyyy', { locale: fr })}, {booking.start_time} – {booking.end_time}</span>
          <span><StatusBadge status={booking.status} /></span>
          {booking.admin_notes && <span className="sc-muted">Note de l&apos;administrateur : {booking.admin_notes}</span>}
        </div>
      )}
    </aside>
  )
}

function SuccessCard({ result, editing, onBookAgain }) {
  const booking = result.booking
  const pending = booking.status === 'pending'
  const heading = editing ? 'Réservation modifiée' : pending ? 'Demande envoyée' : 'Réservation confirmée'
  const text = pending
    ? 'Un administrateur doit valider votre demande. Vous pouvez suivre son statut dans vos réservations.'
    : 'Le créneau est à vous. Retrouvez cette réservation dans la liste de vos réservations.'

  return (
    <div className="sc-card sc-card-body" role="status" style={{ display: 'grid', gap: '1rem', justifyItems: 'start' }}>
      <span style={{ width: 52, height: 52, borderRadius: '50%', display: 'grid', placeItems: 'center',
        background: pending ? 'var(--sc-warning-bg)' : 'var(--sc-success-bg)', color: pending ? 'var(--sc-warning-text)' : 'var(--sc-success-text)' }}>
        {pending ? <Ico.Clock width={26} height={26} /> : <Ico.Check width={26} height={26} />}
      </span>
      <div>
        <h2>{heading}</h2>
        <p className="sc-muted" style={{ marginTop: '.25rem' }}>{text}</p>
        {!editing && result.occurrenceCount > 1 && (
          <p className="sc-muted">{result.occurrenceCount} créneaux hebdomadaires ont été réservés.</p>
        )}
      </div>
      <div className="sc-alert sc-info">
        <Ico.Calendar />
        <div>
          <strong>{booking.facility_name}</strong> · {format(parseISO(booking.date), 'EEEE d MMMM yyyy', { locale: fr })},{' '}
          {booking.start_time} – {booking.end_time}
          <div style={{ marginTop: '.35rem' }}><StatusBadge status={booking.status} /></div>
        </div>
      </div>
      <div style={{ display: 'flex', gap: '.6rem', flexWrap: 'wrap' }}>
        <Link to="/bookings" className="sc-btn sc-primary"><Ico.List />Voir mes réservations</Link>
        <button type="button" className="sc-btn sc-ghost" onClick={onBookAgain}><Ico.Plus />Réserver un autre créneau</button>
        <Link to="/facilities" className="sc-btn sc-ghost">Parcourir les salles</Link>
      </div>
    </div>
  )
}
