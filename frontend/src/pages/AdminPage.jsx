import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import axios from 'axios';
import AdminPanel from '../components/AdminPanel';

function getRelativeDate(daysFromToday) {
  const d = new Date();
  d.setDate(d.getDate() + daysFromToday);
  return d.toISOString().slice(0, 10);
}

const DEMO_FACILITIES = [
  {
    id: 1,
    name: 'Amphithéâtre Ibn Khaldoun',
    location: 'Bâtiment A - Rez-de-chaussée',
    capacity: 180,
    facility_type: 'Amphithéâtre',
    description: 'Grand amphithéâtre équipé pour les conférences, soutenances et cours magistraux.',
    amenities: ['Vidéoprojecteur 4K', 'Sonorisation', 'Micros sans fil', 'Wi-Fi'],
    requires_approval: true,
    is_active: true,
  },
  {
    id: 2,
    name: 'Salle de Conférence Al Khawarizmi',
    location: 'Bâtiment Principal - 1er étage',
    capacity: 60,
    facility_type: 'Salle de conférence',
    description: 'Espace modulable dédié aux séminaires et ateliers.',
    amenities: ['Écran interactif', 'Visioconférence', 'Wi-Fi'],
    requires_approval: true,
    is_active: true,
  },
  {
    id: 3,
    name: 'Laboratoire DevOps & Cloud',
    location: 'Bloc Informatique - Salle B12',
    capacity: 32,
    facility_type: 'Laboratoire',
    description: 'Laboratoire informatique dédié aux TP Docker, Kubernetes et CI/CD.',
    amenities: ['32 Postes Linux', 'Vidéoprojecteur', 'Fibre optique'],
    requires_approval: true,
    is_active: true,
  },
  {
    id: 4,
    name: 'Laboratoire Réseaux Cisco',
    location: 'Bloc Informatique - Salle B08',
    capacity: 24,
    facility_type: 'Laboratoire',
    description: 'Baies de brassage et équipements réseau Cisco.',
    amenities: ['Baies Cisco', 'Vidéoprojecteur', 'Wi-Fi'],
    requires_approval: false,
    is_active: true,
  },
  {
    id: 5,
    name: 'Salle Collaborative S1',
    location: 'Bibliothèque Universitaire - Niveau 2',
    capacity: 16,
    facility_type: 'Salle de réunion',
    description: 'Espace calme pour réunions de projets étudiants.',
    amenities: ['Tableau blanc', 'Écran HDMI', 'Wi-Fi'],
    requires_approval: false,
    is_active: true,
  },
  {
    id: 6,
    name: 'Salle Multimédia M02',
    location: 'Annexe B - Rez-de-chaussée',
    capacity: 20,
    facility_type: 'Laboratoire',
    description: 'En maintenance audiovisuelle.',
    amenities: ['Système audio', 'Vidéoprojecteur'],
    requires_approval: true,
    is_active: false,
  },
];

const DEMO_BOOKINGS = [
  {
    id: 1,
    facility_id: 1,
    facility_name: 'Amphithéâtre Ibn Khaldoun',
    user_name: 'Dr. Karim Bennani',
    user_email: 'k.bennani@usms.ac.ma',
    date: getRelativeDate(1),
    start_time: '09:00',
    end_time: '12:00',
    status: 'PENDING',
    purpose: 'Conférence Architecture Cloud & DevOps',
    attendees: 140,
    admin_notes: '',
  },
  {
    id: 2,
    facility_id: 3,
    facility_name: 'Laboratoire DevOps & Cloud',
    user_name: 'Amal Nekhdou',
    user_email: 'a.nekhdou@usms.ac.ma',
    date: getRelativeDate(1),
    start_time: '14:00',
    end_time: '17:00',
    status: 'PENDING',
    purpose: 'Atelier pratique CI/CD Jenkins & Kubernetes',
    attendees: 28,
    admin_notes: '',
  },
  {
    id: 3,
    facility_id: 2,
    facility_name: 'Salle de Conférence Al Khawarizmi',
    user_name: 'Prof. Salma El Idrissi',
    user_email: 's.elidrissi@usms.ac.ma',
    date: getRelativeDate(2),
    start_time: '10:00',
    end_time: '12:30',
    status: 'PENDING',
    purpose: 'Soutenance de projets PFE - Filière Réseaux',
    attendees: 45,
    admin_notes: '',
  },
  {
    id: 4,
    facility_id: 3,
    facility_name: 'Laboratoire DevOps & Cloud',
    user_name: 'Dr. Karim Bennani',
    user_email: 'k.bennani@usms.ac.ma',
    date: getRelativeDate(3),
    start_time: '08:30',
    end_time: '11:30',
    status: 'CONFIRMED',
    purpose: 'TP Docker & Conteneurisation - S5',
    attendees: 30,
    admin_notes: 'Validé par administration.',
  },
  {
    id: 5,
    facility_id: 1,
    facility_name: 'Amphithéâtre Ibn Khaldoun',
    user_name: 'Youssef Amrani',
    user_email: 'y.amrani@usms.ac.ma',
    date: getRelativeDate(5),
    start_time: '14:00',
    end_time: '18:00',
    status: 'REJECTED',
    purpose: 'Tournoi e-sport étudiant',
    attendees: 120,
    admin_notes: 'Amphithéâtre réservé aux activités académiques.',
  },
];

const DEMO_BOOKINGS_KEY = 'smartcampus_demo_bookings';
const DEMO_FACILITIES_KEY = 'smartcampus_demo_facilities';

function readDemoStorage(key, fallback) {
  try {
    const raw = window.localStorage.getItem(key);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed)) return parsed;
    }
  } catch {
    // ignore corrupted localStorage
  }
  window.localStorage.setItem(key, JSON.stringify(fallback));
  return fallback;
}

function writeDemoStorage(key, data) {
  try {
    window.localStorage.setItem(key, JSON.stringify(data));
  } catch {
    // ignore storage quota errors
  }
}

function readStoredUser() {
  try {
    const raw = window.localStorage.getItem('user');
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

function getAuthHeaders() {
  const token = window.localStorage.getItem('token') || window.localStorage.getItem('jwtToken');
  return token ? { Authorization: `Bearer ${token}` } : {};
}

export default function AdminPage() {
  const [bookings, setBookings] = useState([]);
  const [facilities, setFacilities] = useState([]);
  const [loading, setLoading] = useState(true);
  const [demoMode, setDemoMode] = useState(false);
  const [busyId, setBusyId] = useState(null);
  const [feedback, setFeedback] = useState(null);

  const currentUser = readStoredUser();
  const isNonAdminUser =
    currentUser && String(currentUser.role || '').toUpperCase() !== 'ADMIN';

  const loadData = useCallback(async () => {
    setLoading(true);
    const headers = getAuthHeaders();
    try {
      const [bookingsRes, facilitiesRes] = await Promise.all([
        axios.get('/api/bookings', { headers }),
        axios.get('/api/facilities', { headers }),
      ]);
      setBookings(Array.isArray(bookingsRes.data) ? bookingsRes.data : []);
      setFacilities(Array.isArray(facilitiesRes.data) ? facilitiesRes.data : []);
      setDemoMode(false);
    } catch {
      setBookings(readDemoStorage(DEMO_BOOKINGS_KEY, DEMO_BOOKINGS));
      setFacilities(readDemoStorage(DEMO_FACILITIES_KEY, DEMO_FACILITIES));
      setDemoMode(true);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const summary = useMemo(() => {
    const pending = bookings.filter((b) => String(b.status).toUpperCase() === 'PENDING').length;
    const confirmed = bookings.filter((b) => String(b.status).toUpperCase() === 'CONFIRMED').length;
    const activeRooms = facilities.filter((f) => (f.is_active ?? f.isActive) !== false).length;
    const inactiveRooms = facilities.length - activeRooms;
    return { pending, confirmed, activeRooms, inactiveRooms };
  }, [bookings, facilities]);

  const handleApproveBooking = async (bookingId, notes) => {
    setBusyId(bookingId);
    setFeedback(null);
    if (demoMode) {
      setBookings((prev) => {
        const updated = prev.map((b) =>
          b.id === bookingId ? { ...b, status: 'CONFIRMED', admin_notes: notes || '' } : b
        );
        writeDemoStorage(DEMO_BOOKINGS_KEY, updated);
        return updated;
      });
      setFeedback({ type: 'success', text: `Réservation #${bookingId} confirmée (sauvegardée en local).` });
      setBusyId(null);
      return;
    }

    try {
      const headers = getAuthHeaders();
      await axios.patch(
        `/api/bookings/${bookingId}/approve`,
        { admin_notes: notes || '' },
        { headers }
      );
      await loadData();
      setFeedback({ type: 'success', text: `Réservation #${bookingId} acceptée avec succès.` });
    } catch (err) {
      setFeedback({
        type: 'danger',
        text: err.response?.data?.message || 'Erreur lors de la confirmation de la réservation.',
      });
    } finally {
      setBusyId(null);
    }
  };

  const handleRejectBooking = async (bookingId, notes) => {
    setBusyId(bookingId);
    setFeedback(null);
    if (demoMode) {
      setBookings((prev) => {
        const updated = prev.map((b) =>
          b.id === bookingId ? { ...b, status: 'REJECTED', admin_notes: notes } : b
        );
        writeDemoStorage(DEMO_BOOKINGS_KEY, updated);
        return updated;
      });
      setFeedback({ type: 'success', text: `Réservation #${bookingId} refusée (sauvegardée en local).` });
      setBusyId(null);
      return;
    }

    try {
      const headers = getAuthHeaders();
      await axios.patch(
        `/api/bookings/${bookingId}/reject`,
        { admin_notes: notes },
        { headers }
      );
      await loadData();
      setFeedback({ type: 'success', text: `Réservation #${bookingId} refusée et demandeur notifié.` });
    } catch (err) {
      setFeedback({
        type: 'danger',
        text: err.response?.data?.message || 'Erreur lors du refus de la réservation.',
      });
    } finally {
      setBusyId(null);
    }
  };

  const handleSaveFacility = async (payload, editingId) => {
    setFeedback(null);
    if (demoMode) {
      if (editingId) {
        setFacilities((prev) => {
          const updated = prev.map((f) => (f.id === editingId ? { ...f, ...payload } : f));
          writeDemoStorage(DEMO_FACILITIES_KEY, updated);
          return updated;
        });
        setFeedback({ type: 'success', text: `Salle « ${payload.name} » mise à jour (sauvegardée en local).` });
      } else {
        setFacilities((prev) => {
          const nextId = prev.reduce((max, f) => Math.max(max, Number(f.id) || 0), 0) + 1;
          const updated = [...prev, { id: nextId, ...payload }];
          writeDemoStorage(DEMO_FACILITIES_KEY, updated);
          return updated;
        });
        setFeedback({ type: 'success', text: `Salle « ${payload.name} » ajoutée (sauvegardée en local).` });
      }
      return;
    }

    try {
      const headers = getAuthHeaders();
      if (editingId) {
        await axios.put(`/api/facilities/${editingId}`, payload, { headers });
        setFeedback({ type: 'success', text: `Salle « ${payload.name} » mise à jour.` });
      } else {
        await axios.post('/api/facilities', payload, { headers });
        setFeedback({ type: 'success', text: `Salle « ${payload.name} » créée.` });
      }
      await loadData();
    } catch (err) {
      setFeedback({
        type: 'danger',
        text: err.response?.data?.message || 'Erreur lors de la sauvegarde de la salle.',
      });
    }
  };

  const handleToggleFacility = async (facility) => {
    const currentActive = (facility.is_active ?? facility.isActive) !== false;
    const nextActive = !currentActive;
    setBusyId(`facility-${facility.id}`);
    setFeedback(null);

    if (demoMode) {
      setFacilities((prev) => {
        const updated = prev.map((f) => (f.id === facility.id ? { ...f, is_active: nextActive } : f));
        writeDemoStorage(DEMO_FACILITIES_KEY, updated);
        return updated;
      });
      setFeedback({
        type: 'success',
        text: `Salle « ${facility.name} » ${nextActive ? 'réactivée' : 'désactivée'} (sauvegardée en local).`,
      });
      setBusyId(null);
      return;
    }

    try {
      const headers = getAuthHeaders();
      await axios.put(
        `/api/facilities/${facility.id}`,
        { ...facility, is_active: nextActive },
        { headers }
      );
      await loadData();
      setFeedback({
        type: 'success',
        text: `Salle « ${facility.name} » ${nextActive ? 'réactivée' : 'désactivée'}.`,
      });
    } catch (err) {
      setFeedback({
        type: 'danger',
        text: err.response?.data?.message || 'Impossible de modifier le statut de la salle.',
      });
    } finally {
      setBusyId(null);
    }
  };

  const handleResetDemo = () => {
    writeDemoStorage(DEMO_BOOKINGS_KEY, DEMO_BOOKINGS);
    writeDemoStorage(DEMO_FACILITIES_KEY, DEMO_FACILITIES);
    setBookings(DEMO_BOOKINGS);
    setFacilities(DEMO_FACILITIES);
    setFeedback({ type: 'success', text: 'Données de démonstration réinitialisées.' });
  };

  if (isNonAdminUser) {
    return (
      <div className="sc-card" style={{ maxWidth: '580px', margin: '40px auto', textAlign: 'center' }}>
        <h1 className="sc-page-title" style={{ fontSize: '1.4rem', marginBottom: '10px' }}>
          Accès restreint
        </h1>
        <p style={{ color: 'var(--sc-text-muted)', marginBottom: '20px' }}>
          Cette interface est réservée aux comptes ayant le rôle <strong>ADMIN</strong>.
        </p>
        <Link to="/dashboard" className="sc-btn sc-btn-primary">
          Retour au tableau de bord
        </Link>
      </div>
    );
  }

  return (
    <div>
      <div className="sc-page-header">
        <div>
          <h1 className="sc-page-title">Administration SmartCampus</h1>
          <p className="sc-page-subtitle">
            Validation des demandes en attente, arbitrage motivé et administration des salles du campus.
          </p>
        </div>
        <button type="button" className="sc-btn sc-btn-secondary" onClick={loadData} disabled={loading}>
          {loading ? 'Actualisation...' : 'Actualiser'}
        </button>
      </div>

      {demoMode && (
        <div className="sc-alert sc-alert-info" role="status">
          <span>
            Mode démonstration interactif : les actions Accepter / Refuser / Gérer les salles sont sauvegardées localement (localStorage) en attendant l&apos;intégration des API Salles & Réservations.
          </span>
          <button
            type="button"
            className="sc-btn sc-btn-secondary sc-btn-sm"
            onClick={handleResetDemo}
          >
            Réinitialiser démo
          </button>
        </div>
      )}

      {feedback && (
        <div
          className={`sc-alert ${feedback.type === 'danger' ? 'sc-alert-danger' : 'sc-alert-success'}`}
          role="alert"
        >
          <span>{feedback.text}</span>
          <button
            type="button"
            className="sc-btn sc-btn-secondary sc-btn-sm"
            onClick={() => setFeedback(null)}
          >
            Fermer
          </button>
        </div>
      )}

      <section className="sc-kpi-grid" aria-label="Résumé administratif">
        <div className="sc-kpi-card">
          <span className="sc-kpi-label">À valider</span>
          <span className="sc-kpi-value" style={{ color: 'var(--sc-warning)' }}>
            {summary.pending}
          </span>
          <span className="sc-kpi-meta">Demandes en statut PENDING</span>
        </div>

        <div className="sc-kpi-card">
          <span className="sc-kpi-label">Confirmées</span>
          <span className="sc-kpi-value" style={{ color: 'var(--sc-success)' }}>
            {summary.confirmed}
          </span>
          <span className="sc-kpi-meta">Réservations validées</span>
        </div>

        <div className="sc-kpi-card">
          <span className="sc-kpi-label">Salles actives</span>
          <span className="sc-kpi-value">{summary.activeRooms}</span>
          <span className="sc-kpi-meta">Disponibles à la réservation</span>
        </div>

        <div className="sc-kpi-card">
          <span className="sc-kpi-label">Hors service</span>
          <span className="sc-kpi-value" style={{ color: 'var(--sc-danger)' }}>
            {summary.inactiveRooms}
          </span>
          <span className="sc-kpi-meta">Salles désactivées / maintenance</span>
        </div>
      </section>

      <AdminPanel
        bookings={bookings}
        facilities={facilities}
        busyId={busyId}
        onApproveBooking={handleApproveBooking}
        onRejectBooking={handleRejectBooking}
        onSaveFacility={handleSaveFacility}
        onToggleFacility={handleToggleFacility}
      />
    </div>
  );
}
