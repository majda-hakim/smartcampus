/* eslint-disable react/prop-types */
import { useMemo, useState } from 'react';

const STATUS_BADGES = {
  PENDING: { label: 'En attente', className: 'sc-badge-pending' },
  CONFIRMED: { label: 'Confirmée', className: 'sc-badge-confirmed' },
  REJECTED: { label: 'Refusée', className: 'sc-badge-rejected' },
  CANCELLED: { label: 'Annulée', className: 'sc-badge-cancelled' },
};

const EMPTY_FACILITY_FORM = {
  name: '',
  location: '',
  capacity: 30,
  facility_type: 'Salle de cours',
  description: '',
  amenitiesText: '',
  requires_approval: false,
  is_active: true,
};

function normalizeStatus(status) {
  return String(status || 'PENDING').toUpperCase();
}

export default function AdminPanel({
  bookings = [],
  facilities = [],
  busyId = null,
  onApproveBooking,
  onRejectBooking,
  onSaveFacility,
  onToggleFacility,
}) {
  const [activeTab, setActiveTab] = useState('pending');
  const [searchTerm, setSearchTerm] = useState('');

  // Modal state for approve / reject notes
  const [decisionModal, setDecisionModal] = useState(null); // { type: 'approve' | 'reject', booking }
  const [adminNotes, setAdminNotes] = useState('');
  const [noteError, setNoteError] = useState('');

  // Modal state for facility create / edit
  const [facilityModalOpen, setFacilityModalOpen] = useState(false);
  const [editingFacilityId, setEditingFacilityId] = useState(null);
  const [facilityForm, setFacilityForm] = useState(EMPTY_FACILITY_FORM);
  const [facilityError, setFacilityError] = useState('');

  const pendingCount = useMemo(
    () => bookings.filter((b) => normalizeStatus(b.status) === 'PENDING').length,
    [bookings]
  );

  const filteredBookings = useMemo(() => {
    const q = searchTerm.trim().toLowerCase();
    return bookings.filter((b) => {
      const status = normalizeStatus(b.status);
      if (activeTab === 'pending' && status !== 'PENDING') return false;

      if (!q) return true;
      const facilityName = (b.facility_name ?? b.facilityName ?? b.facility?.name ?? '').toLowerCase();
      const userName = (b.user_name ?? b.userName ?? b.user?.name ?? '').toLowerCase();
      const userEmail = (b.user_email ?? b.userEmail ?? b.user?.email ?? '').toLowerCase();
      const purpose = (b.purpose ?? '').toLowerCase();
      return (
        facilityName.includes(q) ||
        userName.includes(q) ||
        userEmail.includes(q) ||
        purpose.includes(q)
      );
    });
  }, [bookings, activeTab, searchTerm]);

  const filteredFacilities = useMemo(() => {
    const q = searchTerm.trim().toLowerCase();
    if (!q) return facilities;
    return facilities.filter((f) => {
      const name = (f.name ?? '').toLowerCase();
      const location = (f.location ?? '').toLowerCase();
      const type = (f.facility_type ?? f.facilityType ?? '').toLowerCase();
      return name.includes(q) || location.includes(q) || type.includes(q);
    });
  }, [facilities, searchTerm]);

  const openDecisionModal = (type, booking) => {
    setDecisionModal({ type, booking });
    setAdminNotes(booking.admin_notes ?? booking.adminNotes ?? '');
    setNoteError('');
  };

  const closeDecisionModal = () => {
    setDecisionModal(null);
    setAdminNotes('');
    setNoteError('');
  };

  const submitDecision = async (e) => {
    e.preventDefault();
    if (!decisionModal) return;

    const trimmed = adminNotes.trim();
    if (decisionModal.type === 'reject' && !trimmed) {
      setNoteError('Veuillez indiquer un motif de refus pour informer le demandeur.');
      return;
    }

    if (decisionModal.type === 'approve') {
      await onApproveBooking?.(decisionModal.booking.id, trimmed);
    } else {
      await onRejectBooking?.(decisionModal.booking.id, trimmed);
    }
    closeDecisionModal();
  };

  const openCreateFacility = () => {
    setEditingFacilityId(null);
    setFacilityForm(EMPTY_FACILITY_FORM);
    setFacilityError('');
    setFacilityModalOpen(true);
  };

  const openEditFacility = (facility) => {
    setEditingFacilityId(facility.id);
    setFacilityForm({
      name: facility.name ?? '',
      location: facility.location ?? '',
      capacity: facility.capacity ?? 20,
      facility_type: facility.facility_type ?? facility.facilityType ?? 'Salle de cours',
      description: facility.description ?? '',
      amenitiesText: Array.isArray(facility.amenities) ? facility.amenities.join(', ') : '',
      requires_approval: Boolean(facility.requires_approval ?? facility.requiresApproval),
      is_active: (facility.is_active ?? facility.isActive) !== false,
    });
    setFacilityError('');
    setFacilityModalOpen(true);
  };

  const submitFacility = async (e) => {
    e.preventDefault();
    if (!facilityForm.name.trim() || !facilityForm.location.trim()) {
      setFacilityError('Le nom et la localisation de la salle sont obligatoires.');
      return;
    }
    if (Number(facilityForm.capacity) <= 0) {
      setFacilityError('La capacité doit être strictement positive.');
      return;
    }

    const payload = {
      name: facilityForm.name.trim(),
      location: facilityForm.location.trim(),
      capacity: Number(facilityForm.capacity),
      facility_type: facilityForm.facility_type,
      description: facilityForm.description.trim(),
      amenities: facilityForm.amenitiesText
        .split(',')
        .map((item) => item.trim())
        .filter(Boolean),
      requires_approval: Boolean(facilityForm.requires_approval),
      is_active: Boolean(facilityForm.is_active),
    };

    await onSaveFacility?.(payload, editingFacilityId);
    setFacilityModalOpen(false);
  };

  return (
    <div style={{ display: 'grid', gap: '20px' }}>
      <div
        style={{
          display: 'flex',
          flexWrap: 'wrap',
          justifyContent: 'space-between',
          alignItems: 'center',
          gap: '12px',
        }}
      >
        <div className="sc-tabs" role="tablist" aria-label="Sections d'administration">
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'pending'}
            className={`sc-tab${activeTab === 'pending' ? ' active' : ''}`}
            onClick={() => setActiveTab('pending')}
          >
            Demandes en attente ({pendingCount})
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'all'}
            className={`sc-tab${activeTab === 'all' ? ' active' : ''}`}
            onClick={() => setActiveTab('all')}
          >
            Toutes les réservations ({bookings.length})
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'facilities'}
            className={`sc-tab${activeTab === 'facilities' ? ' active' : ''}`}
            onClick={() => setActiveTab('facilities')}
          >
            Gestion des salles ({facilities.length})
          </button>
        </div>

        <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap', alignItems: 'center' }}>
          <input
            type="search"
            className="sc-input"
            style={{ width: '240px' }}
            placeholder={
              activeTab === 'facilities'
                ? 'Rechercher une salle...'
                : 'Rechercher demandeur, salle, motif...'
            }
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            aria-label="Recherche administration"
          />
          {activeTab === 'facilities' && (
            <button type="button" className="sc-btn sc-btn-primary" onClick={openCreateFacility}>
              + Ajouter une salle
            </button>
          )}
        </div>
      </div>

      {activeTab !== 'facilities' ? (
        <div className="sc-card" style={{ padding: 0, overflow: 'hidden' }}>
          <div className="sc-table-wrap">
            <table className="sc-table">
              <thead>
                <tr>
                  <th>Demandeur</th>
                  <th>Salle</th>
                  <th>Date & Créneau</th>
                  <th>Participants</th>
                  <th>Motif & Notes</th>
                  <th>Statut</th>
                  <th style={{ textAlign: 'right' }}>Décision</th>
                </tr>
              </thead>
              <tbody>
                {filteredBookings.length === 0 ? (
                  <tr>
                    <td colSpan={7} className="sc-empty-state">
                      {activeTab === 'pending'
                        ? 'Aucune demande en attente de validation.'
                        : 'Aucune réservation trouvée.'}
                    </td>
                  </tr>
                ) : (
                  filteredBookings.map((booking) => {
                    const status = normalizeStatus(booking.status);
                    const badge = STATUS_BADGES[status] || STATUS_BADGES.PENDING;
                    const facilityName =
                      booking.facility_name ?? booking.facilityName ?? booking.facility?.name ?? '—';
                    const userName = booking.user_name ?? booking.userName ?? booking.user?.name ?? '—';
                    const userEmail = booking.user_email ?? booking.userEmail ?? booking.user?.email ?? '';
                    const startTime = String(booking.start_time ?? booking.startTime ?? '').slice(0, 5);
                    const endTime = String(booking.end_time ?? booking.endTime ?? '').slice(0, 5);
                    const notes = booking.admin_notes ?? booking.adminNotes;
                    const isBusy = busyId === booking.id;

                    return (
                      <tr key={booking.id}>
                        <td>
                          <strong>{userName}</strong>
                          {userEmail && (
                            <div style={{ fontSize: '0.78rem', color: 'var(--sc-text-muted)' }}>
                              {userEmail}
                            </div>
                          )}
                        </td>
                        <td>
                          <strong>{facilityName}</strong>
                        </td>
                        <td>
                          <div>{booking.date}</div>
                          <div style={{ fontSize: '0.78rem', color: 'var(--sc-text-muted)' }}>
                            {startTime} – {endTime}
                          </div>
                        </td>
                        <td>{booking.attendees ?? '—'}</td>
                        <td style={{ maxWidth: '280px' }}>
                          <div>{booking.purpose || '—'}</div>
                          {notes && (
                            <div
                              style={{
                                marginTop: '4px',
                                fontSize: '0.78rem',
                                color: 'var(--sc-text-muted)',
                              }}
                            >
                              Note admin : {notes}
                            </div>
                          )}
                        </td>
                        <td>
                          <span className={`sc-badge ${badge.className}`}>{badge.label}</span>
                        </td>
                        <td style={{ textAlign: 'right', whiteSpace: 'nowrap' }}>
                          {status === 'PENDING' ? (
                            <div style={{ display: 'inline-flex', gap: '8px' }}>
                              <button
                                type="button"
                                className="sc-btn sc-btn-success sc-btn-sm"
                                disabled={isBusy}
                                onClick={() => openDecisionModal('approve', booking)}
                              >
                                Accepter
                              </button>
                              <button
                                type="button"
                                className="sc-btn sc-btn-danger sc-btn-sm"
                                disabled={isBusy}
                                onClick={() => openDecisionModal('reject', booking)}
                              >
                                Refuser
                              </button>
                            </div>
                          ) : (
                            <span style={{ fontSize: '0.8rem', color: 'var(--sc-text-muted)' }}>
                              Traitée
                            </span>
                          )}
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </div>
      ) : (
        <div className="sc-card" style={{ padding: 0, overflow: 'hidden' }}>
          <div className="sc-table-wrap">
            <table className="sc-table">
              <thead>
                <tr>
                  <th>Salle</th>
                  <th>Type</th>
                  <th>Localisation</th>
                  <th>Capacité</th>
                  <th>Validation</th>
                  <th>État</th>
                  <th style={{ textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {filteredFacilities.length === 0 ? (
                  <tr>
                    <td colSpan={7} className="sc-empty-state">
                      Aucune salle ne correspond à votre recherche.
                    </td>
                  </tr>
                ) : (
                  filteredFacilities.map((facility) => {
                    const isActive = (facility.is_active ?? facility.isActive) !== false;
                    const requiresApproval = Boolean(
                      facility.requires_approval ?? facility.requiresApproval
                    );
                    const facilityType = facility.facility_type ?? facility.facilityType ?? 'Espace';
                    const isBusy = busyId === `facility-${facility.id}`;

                    return (
                      <tr key={facility.id}>
                        <td>
                          <strong>{facility.name}</strong>
                        </td>
                        <td>
                          <span className="sc-badge sc-badge-info">{facilityType}</span>
                        </td>
                        <td>{facility.location}</td>
                        <td>{facility.capacity} places</td>
                        <td>
                          <span
                            className={`sc-badge ${
                              requiresApproval ? 'sc-badge-pending' : 'sc-badge-confirmed'
                            }`}
                          >
                            {requiresApproval ? 'Admin requis' : 'Automatique'}
                          </span>
                        </td>
                        <td>
                          <span
                            className={`sc-badge ${
                              isActive ? 'sc-badge-confirmed' : 'sc-badge-rejected'
                            }`}
                          >
                            {isActive ? 'Active' : 'Désactivée'}
                          </span>
                        </td>
                        <td style={{ textAlign: 'right', whiteSpace: 'nowrap' }}>
                          <div style={{ display: 'inline-flex', gap: '8px' }}>
                            <button
                              type="button"
                              className="sc-btn sc-btn-secondary sc-btn-sm"
                              onClick={() => openEditFacility(facility)}
                            >
                              Modifier
                            </button>
                            <button
                              type="button"
                              className={`sc-btn sc-btn-sm ${
                                isActive ? 'sc-btn-danger' : 'sc-btn-success'
                              }`}
                              disabled={isBusy}
                              onClick={() => onToggleFacility?.(facility)}
                            >
                              {isActive ? 'Désactiver' : 'Réactiver'}
                            </button>
                          </div>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {decisionModal && (
        <div className="sc-modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="decision-modal-title">
          <div className="sc-modal">
            <h2 id="decision-modal-title" className="sc-card-title" style={{ marginBottom: '8px' }}>
              {decisionModal.type === 'approve'
                ? 'Confirmer la réservation'
                : 'Refuser la réservation'}
            </h2>
            <p style={{ margin: '0 0 16px', fontSize: '0.88rem', color: 'var(--sc-text-muted)' }}>
              {decisionModal.booking.facility_name ??
                decisionModal.booking.facilityName ??
                decisionModal.booking.facility?.name}{' '}
              · {decisionModal.booking.date} (
              {String(decisionModal.booking.start_time ?? decisionModal.booking.startTime ?? '').slice(0, 5)}{' '}
              –{' '}
              {String(decisionModal.booking.end_time ?? decisionModal.booking.endTime ?? '').slice(0, 5)}
              )
            </p>

            <form onSubmit={submitDecision} style={{ display: 'grid', gap: '14px' }}>
              <div className="sc-field">
                <label className="sc-label" htmlFor="admin-decision-notes">
                  {decisionModal.type === 'approve'
                    ? 'Note administrative (optionnelle)'
                    : 'Motif du refus (obligatoire)'}
                </label>
                <textarea
                  id="admin-decision-notes"
                  className="sc-textarea"
                  rows={3}
                  placeholder={
                    decisionModal.type === 'approve'
                      ? 'Ex : Salle préparée avec vidéoprojecteur...'
                      : 'Ex : Conflit avec un examen officiel ou maintenance prévue...'
                  }
                  value={adminNotes}
                  onChange={(e) => setAdminNotes(e.target.value)}
                />
                {noteError && (
                  <span style={{ fontSize: '0.82rem', color: 'var(--sc-danger)' }}>{noteError}</span>
                )}
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
                <button type="button" className="sc-btn sc-btn-secondary" onClick={closeDecisionModal}>
                  Annuler
                </button>
                <button
                  type="submit"
                  className={`sc-btn ${
                    decisionModal.type === 'approve' ? 'sc-btn-success' : 'sc-btn-danger'
                  }`}
                >
                  {decisionModal.type === 'approve' ? 'Confirmer' : 'Confirmer le refus'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {facilityModalOpen && (
        <div className="sc-modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="facility-modal-title">
          <div className="sc-modal">
            <h2 id="facility-modal-title" className="sc-card-title" style={{ marginBottom: '14px' }}>
              {editingFacilityId ? 'Modifier la salle' : 'Ajouter une nouvelle salle'}
            </h2>

            <form onSubmit={submitFacility} style={{ display: 'grid', gap: '12px' }}>
              <div className="sc-field">
                <label className="sc-label" htmlFor="facility-name">
                  Nom de la salle
                </label>
                <input
                  id="facility-name"
                  type="text"
                  className="sc-input"
                  value={facilityForm.name}
                  onChange={(e) => setFacilityForm((prev) => ({ ...prev, name: e.target.value }))}
                  required
                />
              </div>

              <div className="sc-grid-2">
                <div className="sc-field">
                  <label className="sc-label" htmlFor="facility-type">
                    Type d&apos;espace
                  </label>
                  <select
                    id="facility-type"
                    className="sc-select"
                    value={facilityForm.facility_type}
                    onChange={(e) =>
                      setFacilityForm((prev) => ({ ...prev, facility_type: e.target.value }))
                    }
                  >
                    <option value="Amphithéâtre">Amphithéâtre</option>
                    <option value="Salle de conférence">Salle de conférence</option>
                    <option value="Laboratoire">Laboratoire</option>
                    <option value="Salle de cours">Salle de cours</option>
                    <option value="Salle de réunion">Salle de réunion</option>
                  </select>
                </div>

                <div className="sc-field">
                  <label className="sc-label" htmlFor="facility-capacity">
                    Capacité (places)
                  </label>
                  <input
                    id="facility-capacity"
                    type="number"
                    min="1"
                    className="sc-input"
                    value={facilityForm.capacity}
                    onChange={(e) =>
                      setFacilityForm((prev) => ({ ...prev, capacity: e.target.value }))
                    }
                    required
                  />
                </div>
              </div>

              <div className="sc-field">
                <label className="sc-label" htmlFor="facility-location">
                  Localisation
                </label>
                <input
                  id="facility-location"
                  type="text"
                  className="sc-input"
                  value={facilityForm.location}
                  onChange={(e) =>
                    setFacilityForm((prev) => ({ ...prev, location: e.target.value }))
                  }
                  required
                />
              </div>

              <div className="sc-field">
                <label className="sc-label" htmlFor="facility-amenities">
                  Équipements (séparés par des virgules)
                </label>
                <input
                  id="facility-amenities"
                  type="text"
                  className="sc-input"
                  placeholder="Vidéoprojecteur, Wi-Fi, Tableau blanc"
                  value={facilityForm.amenitiesText}
                  onChange={(e) =>
                    setFacilityForm((prev) => ({ ...prev, amenitiesText: e.target.value }))
                  }
                />
              </div>

              <div className="sc-field">
                <label className="sc-label" htmlFor="facility-description">
                  Description
                </label>
                <textarea
                  id="facility-description"
                  className="sc-textarea"
                  rows={2}
                  value={facilityForm.description}
                  onChange={(e) =>
                    setFacilityForm((prev) => ({ ...prev, description: e.target.value }))
                  }
                />
              </div>

              <div style={{ display: 'flex', gap: '18px', flexWrap: 'wrap', fontSize: '0.88rem' }}>
                <label style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', cursor: 'pointer' }}>
                  <input
                    type="checkbox"
                    checked={facilityForm.requires_approval}
                    onChange={(e) =>
                      setFacilityForm((prev) => ({
                        ...prev,
                        requires_approval: e.target.checked,
                      }))
                    }
                  />
                  Validation admin requise
                </label>

                <label style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', cursor: 'pointer' }}>
                  <input
                    type="checkbox"
                    checked={facilityForm.is_active}
                    onChange={(e) =>
                      setFacilityForm((prev) => ({ ...prev, is_active: e.target.checked }))
                    }
                  />
                  Salle active
                </label>
              </div>

              {facilityError && (
                <div style={{ fontSize: '0.84rem', color: 'var(--sc-danger)' }}>{facilityError}</div>
              )}

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '4px' }}>
                <button
                  type="button"
                  className="sc-btn sc-btn-secondary"
                  onClick={() => setFacilityModalOpen(false)}
                >
                  Annuler
                </button>
                <button type="submit" className="sc-btn sc-btn-primary">
                  {editingFacilityId ? 'Enregistrer' : 'Créer la salle'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
