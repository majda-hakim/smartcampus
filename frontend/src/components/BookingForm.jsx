/* eslint-disable react/prop-types -- pas de paquet prop-types dans le projet */
/**
 * Formulaire de réservation (création ou modification).
 *
 * Les règles sont vérifiées ici pour guider l'utilisateur, puis de nouveau par
 * le serveur, qui a toujours le dernier mot (chevauchements notamment).
 *
 * @param facility   salle (réponse de GET /api/facilities/{id})
 * @param booking    réservation à modifier, ou absent pour une création
 * @param initial    { date, start, end } pré-remplis (créneau choisi sur la page Salles)
 * @param onSuccess  appelé avec la réservation enregistrée
 * @param onCancel   (optionnel) bouton « Annuler »
 */
import { useMemo, useState } from 'react'
import { addDays, format, parseISO } from 'date-fns'
import { fr } from 'date-fns/locale'
import { api } from '../context/AuthContext'
import AvailabilityGrid from './AvailabilityGrid'
import { Ico } from './BookingLayout'

const MIN_MINUTES = 30
const MAX_MINUTES = 4 * 60
const PURPOSE_MAX = 500
const TIME_RE = /^([01]\d|2[0-3]):[0-5]\d$/

const todayISO = () => format(new Date(), 'yyyy-MM-dd')
const toMinutes = (t) => { const [h, m] = t.split(':').map(Number); return h * 60 + m }

function formatDuration(minutes) {
  const h = Math.floor(minutes / 60)
  const m = minutes % 60
  if (!h) return `${m} min`
  return m ? `${h} h ${String(m).padStart(2, '0')}` : `${h} h`
}

function validate(v, capacity) {
  const e = {}
  if (!v.date) e.date = 'Choisissez une date.'
  if (!TIME_RE.test(v.start_time)) e.start_time = 'Indiquez l\'heure de début (HH:mm).'
  if (!TIME_RE.test(v.end_time)) e.end_time = 'Indiquez l\'heure de fin (HH:mm).'

  if (!e.start_time && !e.end_time) {
    const duration = toMinutes(v.end_time) - toMinutes(v.start_time)
    if (duration <= 0) e.end_time = 'L\'heure de fin doit être après l\'heure de début.'
    else if (duration < MIN_MINUTES || duration > MAX_MINUTES)
      e.end_time = 'La durée doit être comprise entre 30 minutes et 4 heures.'
    else if (toMinutes(v.start_time) % 30 !== 0 || toMinutes(v.end_time) % 30 !== 0)
      e.end_time = 'Les horaires doivent respecter des créneaux de 30 minutes.'
    else if (toMinutes(v.start_time) < 8 * 60 || toMinutes(v.end_time) > 20 * 60)
      e.end_time = 'Les réservations sont possibles entre 08:00 et 20:00.'
  }
  if (v.date && new Date(`${v.date}T12:00:00`).getDay() === 0)
    e.date = 'Les réservations ne sont pas autorisées le dimanche.'
  if (!e.date && !e.start_time && new Date(`${v.date}T${v.start_time}`) < new Date()) {
    e.start_time = 'Ce créneau est déjà passé.'
  }

  const n = Number(v.attendees)
  if (v.attendees === '' || !Number.isInteger(n) || n < 1) e.attendees = 'Au moins 1 participant.'
  else if (n > capacity) e.attendees = `Cette salle accueille au maximum ${capacity} personnes.`

  if (v.purpose.length > PURPOSE_MAX) e.purpose = `${PURPOSE_MAX} caractères maximum.`
  return e
}

export default function BookingForm({ facility, booking, initial, onSuccess, onCancel }) {
  const editing = !!booking

  const [values, setValues] = useState(() => ({
    date: booking?.date || initial?.date || todayISO(),
    start_time: booking?.start_time || initial?.start || '',
    end_time: booking?.end_time || initial?.end || '',
    attendees: String(booking?.attendees ?? 1),
    purpose: booking?.purpose || '',
    recurrence_end_date: '',
  }))
  const [submitted, setSubmitted] = useState(false)
  const [serverError, setServerError] = useState('')
  const [serverFieldErrors, setServerFieldErrors] = useState({})
  const [saving, setSaving] = useState(false)
  const [gridKey, setGridKey] = useState(0)
  const [canJoinWaitlist, setCanJoinWaitlist] = useState(false)
  const [joiningWaitlist, setJoiningWaitlist] = useState(false)
  const [waitlistSuccess, setWaitlistSuccess] = useState('')

  const clientErrors = useMemo(() => validate(values, facility.capacity), [values, facility.capacity])
  const errors = submitted ? { ...serverFieldErrors, ...clientErrors } : serverFieldErrors

  const timesValid = TIME_RE.test(values.start_time) && TIME_RE.test(values.end_time)
  const duration = timesValid ? toMinutes(values.end_time) - toMinutes(values.start_time) : 0

  const scheduleChanged = editing && (values.date !== booking.date
    || values.start_time !== booking.start_time || values.end_time !== booking.end_time)

  const update = (field, value) => {
    setValues((v) => ({ ...v, [field]: value }))
    setServerError('')
    setCanJoinWaitlist(false)
    setWaitlistSuccess('')
    setServerFieldErrors((fe) => {
      if (!(field in fe)) return fe
      const rest = { ...fe }
      delete rest[field]
      return rest
    })
  }
  const onField = (field) => (e) => update(field, e.target.value)

  const handleSlot = (slot) => {
    if (!slot) return
    setValues((v) => ({ ...v, start_time: slot.start, end_time: slot.end }))
    setServerError('')
    setCanJoinWaitlist(false)
    setWaitlistSuccess('')
    setServerFieldErrors({})
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    setSubmitted(true)
    if (Object.keys(clientErrors).length) return

    const payload = {
      date: values.date,
      start_time: values.start_time,
      end_time: values.end_time,
      attendees: Number(values.attendees),
      purpose: values.purpose.trim(),
      ...(values.recurrence_end_date ? { recurrence_end_date: values.recurrence_end_date } : {}),
    }
    setSaving(true)
    setServerError('')
    try {
      const { data } = editing
        ? await api.put(`/bookings/${booking.id}`, payload)
        : await api.post('/bookings', { facility_id: facility.id, ...payload })
      onSuccess({ booking: data.data, occurrenceCount: data.occurrence_count || 1 })
    } catch (err) {
      const message = err.displayMessage || 'La réservation n\'a pas pu être enregistrée.'
      setServerError(message)
      setServerFieldErrors(err.fieldErrors || {})
      setCanJoinWaitlist(!editing && err.response?.status === 409
        && /déjà réservée|demande antérieure|priorité égale/i.test(message))
      // Le créneau a pu être pris entre-temps : on rafraîchit la grille.
      if (err.response?.status === 409) setGridKey((k) => k + 1)
    } finally {
      setSaving(false)
    }
  }

  const joinWaitlist = async () => {
    setJoiningWaitlist(true)
    setCanJoinWaitlist(false)
    try {
      await api.post('/waitlist', {
        facility_id: facility.id,
        date: values.date,
        start_time: values.start_time,
        end_time: values.end_time,
        attendees: Number(values.attendees),
        purpose: values.purpose.trim(),
      })
      setWaitlistSuccess('Vous êtes inscrit sur la liste d’attente. Vous recevrez une notification si le créneau se libère.')
      setServerError('')
    } catch (err) {
      setServerError(err.displayMessage || 'Impossible de rejoindre la liste d’attente.')
    } finally {
      setJoiningWaitlist(false)
    }
  }

  const fieldProps = (field) => ({
    id: `bk-${field}`,
    'aria-invalid': errors[field] ? true : undefined,
    'aria-describedby': errors[field] ? `bk-${field}-err` : undefined,
  })
  const fieldError = (field) => (errors[field]
    ? <span id={`bk-${field}-err`} className="sc-field-err">{errors[field]}</span> : null)

  let statusNote
  if (!editing) {
    statusNote = facility.requires_approval
      ? 'Votre demande sera examinée par un administrateur avant d\'être confirmée.'
      : 'La réservation sera confirmée immédiatement.'
  } else if (scheduleChanged) {
    statusNote = facility.requires_approval
      ? 'Changer l\'horaire renvoie la réservation en attente de validation par un administrateur.'
      : 'Le nouvel horaire sera confirmé immédiatement.'
  }

  return (
    <form className="sc-card sc-card-body" onSubmit={handleSubmit} noValidate style={{ display: 'grid', gap: '1.5rem' }}>
      {/* 1. Date et créneau */}
      <section>
        <h2 className="sc-section-title"><b>1</b>Date et créneau</h2>
        <div style={{ display: 'grid', gap: '1rem' }}>
          <div className="sc-field" style={{ maxWidth: 240 }}>
            <label htmlFor="bk-date">Date</label>
            <input type="date" className="sc-input" min={todayISO()} value={values.date}
              onChange={onField('date')} required {...fieldProps('date')} />
            {fieldError('date')}
          </div>

          {values.date && (
            <>
              <AvailabilityGrid facilityId={facility.id} date={values.date} onSelectSlot={handleSlot} refreshKey={gridKey} />
              {editing && (
                <p className="sc-muted" style={{ fontSize: '.84rem' }}>
                  Votre réservation actuelle apparaît comme occupée dans la grille. Pour décaler l&apos;horaire
                  sur ces créneaux, saisissez les heures ci-dessous.
                </p>
              )}
            </>
          )}

          <div className="sc-row">
            <div className="sc-field">
              <label htmlFor="bk-start_time">Début</label>
              <input type="time" className="sc-input" min="08:00" max="20:00" step={1800} value={values.start_time}
                onChange={onField('start_time')} required {...fieldProps('start_time')} />
              {fieldError('start_time')}
            </div>
            <div className="sc-field">
              <label htmlFor="bk-end_time">Fin</label>
              <input type="time" className="sc-input" min="08:00" max="20:00" step={1800} value={values.end_time}
                onChange={onField('end_time')} required {...fieldProps('end_time')} />
              {fieldError('end_time')}
            </div>
            <div className="sc-field">
              <span style={{ fontSize: '.86rem', fontWeight: 600 }}>Durée</span>
              <span style={{ height: 44, display: 'flex', alignItems: 'center', fontWeight: 600,
                color: duration > MAX_MINUTES || (timesValid && duration <= 0) ? 'var(--sc-danger)' : undefined }}>
                {timesValid && duration > 0 ? formatDuration(duration) : '—'}
                <small className="sc-muted" style={{ fontWeight: 400, marginLeft: '.4rem' }}>(30 min – 4 h)</small>
              </span>
            </div>
          </div>
        </div>
      </section>

      {/* 2. Détails */}
      <section>
        <h2 className="sc-section-title"><b>2</b>Détails</h2>
        <div style={{ display: 'grid', gap: '1rem' }}>
          <div className="sc-field" style={{ maxWidth: 240 }}>
            <label htmlFor="bk-attendees">Participants <small>max. {facility.capacity}</small></label>
            <input type="number" className="sc-input" min={1} max={facility.capacity} step={1}
              value={values.attendees} onChange={onField('attendees')} required {...fieldProps('attendees')} />
            {fieldError('attendees')}
          </div>
          <div className="sc-field">
            <label htmlFor="bk-purpose">Objet <small>{values.purpose.length}/{PURPOSE_MAX}</small></label>
            <textarea className="sc-input" rows={3} maxLength={PURPOSE_MAX} value={values.purpose}
              onChange={onField('purpose')} placeholder="Ex. : réunion de projet, séance de TP, révisions…"
              {...fieldProps('purpose')} />
            {fieldError('purpose')}
          </div>
        </div>
      </section>

      {!editing && (
        <section>
          <h2 className="sc-section-title"><b>3</b>Récurrence</h2>
          <div className="sc-field" style={{ maxWidth: 320 }}>
            <label htmlFor="bk-recurrence-end">Répéter chaque semaine jusqu&apos;au (facultatif)</label>
            <input id="bk-recurrence-end" type="date" className="sc-input"
              min={values.date ? format(addDays(parseISO(values.date), 7), 'yyyy-MM-dd') : undefined}
              max={values.date ? format(addDays(parseISO(values.date), 90), 'yyyy-MM-dd') : undefined}
              value={values.recurrence_end_date}
              onChange={onField('recurrence_end_date')} />
            <small className="sc-muted">Toute la série sera refusée si une seule occurrence est indisponible.</small>
          </div>
        </section>
      )}

      {/* Récapitulatif */}
      {values.date && timesValid && duration > 0 && (
        <div className="sc-alert sc-info" role="status">
          <Ico.Calendar />
          <div>
            <strong>{facility.name}</strong> · {format(parseISO(values.date), 'EEEE d MMMM yyyy', { locale: fr })},{' '}
            {values.start_time} – {values.end_time}
            {statusNote && <div style={{ marginTop: '.2rem' }}>{statusNote}</div>}
          </div>
        </div>
      )}

      {serverError && <div className="sc-alert" role="alert"><Ico.Alert />{serverError}</div>}
      {waitlistSuccess && <div className="sc-alert sc-info" role="status">{waitlistSuccess}</div>}

      <div style={{ display: 'flex', gap: '.75rem', justifyContent: 'flex-end', flexWrap: 'wrap' }}>
        {onCancel && <button type="button" className="sc-btn sc-ghost" onClick={onCancel} disabled={saving}>Annuler</button>}
        {canJoinWaitlist && !values.recurrence_end_date && (
          <button type="button" className="sc-btn sc-ghost" onClick={joinWaitlist} disabled={joiningWaitlist}>
            {joiningWaitlist ? 'Inscription…' : 'Rejoindre la liste d’attente'}
          </button>
        )}
        <button type="submit" className="sc-btn sc-primary" disabled={saving}>
          {saving && <span className="sc-spin" aria-hidden="true" />}
          {editing ? 'Enregistrer les modifications'
            : facility.requires_approval ? 'Envoyer la demande' : 'Confirmer la réservation'}
        </button>
      </div>
    </form>
  )
}
