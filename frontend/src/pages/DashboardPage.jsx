import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import axios from 'axios';

const DEMO_FACILITIES = [
  { id: 1, name: 'Amphithéâtre Ibn Khaldoun', facility_type: 'Amphithéâtre', capacity: 180, is_active: true },
  { id: 2, name: 'Salle de Conférence Al Khawarizmi', facility_type: 'Salle de conférence', capacity: 60, is_active: true },
  { id: 3, name: 'Laboratoire DevOps & Cloud', facility_type: 'Laboratoire', capacity: 32, is_active: true },
  { id: 4, name: 'Laboratoire Réseaux Cisco', facility_type: 'Laboratoire', capacity: 24, is_active: true },
  { id: 5, name: 'Salle Collaborative S1', facility_type: 'Salle de réunion', capacity: 16, is_active: true },
  { id: 6, name: 'Salle Séminaire C204', facility_type: 'Salle de cours', capacity: 40, is_active: true },
  { id: 7, name: 'Salle Multimédia M02', facility_type: 'Laboratoire', capacity: 20, is_active: false },
];

function getRelativeDate(daysFromToday) {
  const d = new Date();
  d.setDate(d.getDate() + daysFromToday);
  return d.toISOString().slice(0, 10);
}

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
    purpose: 'Atelier CI/CD Jenkins & Kubernetes',
    attendees: 28,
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
    purpose: 'Soutenance de projets PFE',
    attendees: 45,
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
  },
  {
    id: 5,
    facility_id: 5,
    facility_name: 'Salle Collaborative S1',
    user_name: 'Amal Nekhdou',
    user_email: 'a.nekhdou@usms.ac.ma',
    date: getRelativeDate(2),
    start_time: '15:00',
    end_time: '17:00',
    status: 'CONFIRMED',
    purpose: 'Réunion de sprint SmartCampus',
    attendees: 8,
  },
  {
    id: 6,
    facility_id: 4,
    facility_name: 'Laboratoire Réseaux Cisco',
    user_name: 'Youssef Amrani',
    user_email: 'y.amrani@usms.ac.ma',
    date: getRelativeDate(4),
    start_time: '09:00',
    end_time: '11:00',
    status: 'CONFIRMED',
    purpose: 'Préparation certification CCNA',
    attendees: 18,
  },
  {
    id: 7,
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
  },
  {
    id: 8,
    facility_id: 6,
    facility_name: 'Salle Séminaire C204',
    user_name: 'Prof. Salma El Idrissi',
    user_email: 's.elidrissi@usms.ac.ma',
    date: getRelativeDate(3),
    start_time: '14:00',
    end_time: '16:00',
    status: 'CANCELLED',
    purpose: 'Séance de rattrapage reportée',
    attendees: 35,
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

const STATUS_META = {
  CONFIRMED: { label: 'Confirmée', badgeClass: 'sc-badge-confirmed', color: 'var(--sc-success)' },
  PENDING: { label: 'En attente', badgeClass: 'sc-badge-pending', color: 'var(--sc-warning)' },
  REJECTED: { label: 'Refusée', badgeClass: 'sc-badge-rejected', color: 'var(--sc-danger)' },
  CANCELLED: { label: 'Annulée', badgeClass: 'sc-badge-cancelled', color: 'var(--sc-text-muted)' },
};

function normalizeStatus(status) {
  return String(status || 'PENDING').toUpperCase();
}

function getDurationHours(start, end) {
  if (!start || !end) return 0;
  const [sh, sm] = String(start).split(':').map(Number);
  const [eh, em] = String(end).split(':').map(Number);
  if (Number.isNaN(sh) || Number.isNaN(eh)) return 0;
  return Math.max(0, eh + (em || 0) / 60 - (sh + (sm || 0) / 60));
}

export default function DashboardPage() {
  const [bookings, setBookings] = useState([]);
  const [facilities, setFacilities] = useState([]);
  const [loading, setLoading] = useState(true);
  const [demoMode, setDemoMode] = useState(false);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [searchQuery, setSearchQuery] = useState('');

  useEffect(() => {
    let active = true;
    const token = window.localStorage.getItem('token') || window.localStorage.getItem('jwtToken');
    const headers = token ? { Authorization: `Bearer ${token}` } : {};

    async function loadDashboardData() {
      setLoading(true);
      try {
        const [bookingsRes, facilitiesRes] = await Promise.all([
          axios.get('/api/bookings', { headers }),
          axios.get('/api/facilities', { headers }),
        ]);

        if (!active) return;
        setBookings(Array.isArray(bookingsRes.data) ? bookingsRes.data : []);
        setFacilities(Array.isArray(facilitiesRes.data) ? facilitiesRes.data : []);
        setDemoMode(false);
      } catch {
        if (!active) return;
        setBookings(readDemoStorage(DEMO_BOOKINGS_KEY, DEMO_BOOKINGS));
        setFacilities(readDemoStorage(DEMO_FACILITIES_KEY, DEMO_FACILITIES));
        setDemoMode(true);
      } finally {
        if (active) setLoading(false);
      }
    }

    loadDashboardData();
    return () => {
      active = false;
    };
  }, []);

  const stats = useMemo(() => {
    const counts = { CONFIRMED: 0, PENDING: 0, REJECTED: 0, CANCELLED: 0 };
    let totalHours = 0;
    const byFacility = new Map();

    bookings.forEach((b) => {
      const status = normalizeStatus(b.status);
      if (counts[status] !== undefined) counts[status] += 1;

      const start = b.start_time ?? b.startTime;
      const end = b.end_time ?? b.endTime;
      const hours = getDurationHours(start, end);
      if (status === 'CONFIRMED' || status === 'PENDING') {
        totalHours += hours;
      }

      const facName = b.facility_name ?? b.facilityName ?? b.facility?.name ?? 'Salle inconnue';
      const entry = byFacility.get(facName) || { name: facName, count: 0, hours: 0 };
      entry.count += 1;
      entry.hours += hours;
      byFacility.set(facName, entry);
    });

    const totalBookings = bookings.length;
    const decided = counts.CONFIRMED + counts.REJECTED;
    const approvalRate = decided > 0 ? Math.round((counts.CONFIRMED / decided) * 100) : 100;
    const activeFacilities = facilities.filter((f) => (f.is_active ?? f.isActive) !== false).length;
    const totalCapacity = facilities
      .filter((f) => (f.is_active ?? f.isActive) !== false)
      .reduce((acc, f) => acc + (Number(f.capacity) || 0), 0);

    const topFacilities = Array.from(byFacility.values()).sort((a, b) => b.count - a.count);

    return {
      totalBookings,
      counts,
      approvalRate,
      totalHours: Math.round(totalHours * 10) / 10,
      activeFacilities,
      totalFacilities: facilities.length,
      totalCapacity,
      topFacilities,
    };
  }, [bookings, facilities]);

  const filteredBookings = useMemo(() => {
    return bookings.filter((b) => {
      const status = normalizeStatus(b.status);
      if (statusFilter !== 'ALL' && status !== statusFilter) return false;

      if (!searchQuery.trim()) return true;
      const q = searchQuery.toLowerCase();
      const fac = (b.facility_name ?? b.facilityName ?? b.facility?.name ?? '').toLowerCase();
      const user = (b.user_name ?? b.userName ?? b.user?.name ?? '').toLowerCase();
      const purpose = (b.purpose ?? '').toLowerCase();
      return fac.includes(q) || user.includes(q) || purpose.includes(q);
    });
  }, [bookings, statusFilter, searchQuery]);

  return (
    <div>
      <div className="sc-page-header">
        <div>
          <h1 className="sc-page-title">Tableau de bord & Statistiques</h1>
          <p className="sc-page-subtitle">
            Vue analytique de l&apos;occupation des salles, des demandes en attente et de l&apos;activité du campus.
          </p>
        </div>
        <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
          <Link to="/admin" className="sc-btn sc-btn-primary">
            Traiter les demandes ({stats.counts.PENDING})
          </Link>
          <Link to="/facilities" className="sc-btn sc-btn-secondary">
            Voir les salles
          </Link>
        </div>
      </div>

      {demoMode && (
        <div className="sc-alert sc-alert-info" role="status">
          <span>
            Mode aperçu démonstration : les statistiques utilisent les données de référence SmartCampus tant que les contrôleurs Salles/Réservations ne sont pas connectés.
          </span>
        </div>
      )}

      <section className="sc-kpi-grid" aria-label="Indicateurs clés">
        <div className="sc-kpi-card">
          <span className="sc-kpi-label">Total Réservations</span>
          <span className="sc-kpi-value">{loading ? '—' : stats.totalBookings}</span>
          <span className="sc-kpi-meta">{stats.totalHours} h planifiées (actives)</span>
        </div>

        <div className="sc-kpi-card">
          <span className="sc-kpi-label">En attente</span>
          <span className="sc-kpi-value" style={{ color: 'var(--sc-warning)' }}>
            {loading ? '—' : stats.counts.PENDING}
          </span>
          <span className="sc-kpi-meta">Demandes nécessitant arbitrage</span>
        </div>

        <div className="sc-kpi-card">
          <span className="sc-kpi-label">Taux d&apos;approbation</span>
          <span className="sc-kpi-value" style={{ color: 'var(--sc-success)' }}>
            {loading ? '—' : `${stats.approvalRate}%`}
          </span>
          <span className="sc-kpi-meta">
            {stats.counts.CONFIRMED} confirmée(s) · {stats.counts.REJECTED} refusée(s)
          </span>
        </div>

        <div className="sc-kpi-card">
          <span className="sc-kpi-label">Parc de salles</span>
          <span className="sc-kpi-value">{loading ? '—' : `${stats.activeFacilities}/${stats.totalFacilities}`}</span>
          <span className="sc-kpi-meta">{stats.totalCapacity} places actives au total</span>
        </div>
      </section>

      <section className="sc-grid-2" style={{ marginBottom: '24px' }}>
        <div className="sc-card">
          <div className="sc-card-header">
            <h2 className="sc-card-title">Répartition par statut</h2>
            <span className="sc-badge sc-badge-info">{stats.totalBookings} demandes</span>
          </div>
          <div style={{ display: 'grid', gap: '14px' }}>
            {Object.entries(STATUS_META).map(([key, meta]) => {
              const count = stats.counts[key] || 0;
              const pct = stats.totalBookings > 0 ? Math.round((count / stats.totalBookings) * 100) : 0;
              return (
                <div key={key}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.86rem', marginBottom: '6px' }}>
                    <span style={{ fontWeight: 600 }}>{meta.label}</span>
                    <span style={{ color: 'var(--sc-text-muted)' }}>
                      {count} ({pct}%)
                    </span>
                  </div>
                  <div className="sc-progress-track">
                    <div
                      className="sc-progress-fill"
                      style={{ width: `${pct}%`, background: meta.color }}
                    />
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <div className="sc-card">
          <div className="sc-card-header">
            <h2 className="sc-card-title">Salles les plus sollicitées</h2>
            <span className="sc-badge sc-badge-info">Top occupation</span>
          </div>
          {stats.topFacilities.length === 0 ? (
            <div className="sc-empty-state">Aucune donnée d&apos;occupation disponible.</div>
          ) : (
            <div style={{ display: 'grid', gap: '14px' }}>
              {stats.topFacilities.slice(0, 5).map((item) => {
                const maxCount = stats.topFacilities[0]?.count || 1;
                const pct = Math.round((item.count / maxCount) * 100);
                return (
                  <div key={item.name}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.86rem', marginBottom: '6px' }}>
                      <span style={{ fontWeight: 600 }}>{item.name}</span>
                      <span style={{ color: 'var(--sc-text-muted)' }}>
                        {item.count} rés. · {Math.round(item.hours * 10) / 10} h
                      </span>
                    </div>
                    <div className="sc-progress-track">
                      <div className="sc-progress-fill" style={{ width: `${pct}%` }} />
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </section>

      <section className="sc-card">
        <div className="sc-card-header" style={{ flexWrap: 'wrap' }}>
          <h2 className="sc-card-title">Suivi des réservations récentes</h2>
          <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap', alignItems: 'center' }}>
            <input
              type="search"
              className="sc-input"
              style={{ width: '230px' }}
              placeholder="Rechercher salle, demandeur..."
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              aria-label="Rechercher une réservation"
            />
            <select
              className="sc-select"
              style={{ width: '170px' }}
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              aria-label="Filtrer par statut"
            >
              <option value="ALL">Tous les statuts</option>
              <option value="PENDING">En attente</option>
              <option value="CONFIRMED">Confirmées</option>
              <option value="REJECTED">Refusées</option>
              <option value="CANCELLED">Annulées</option>
            </select>
          </div>
        </div>

        <div className="sc-table-wrap">
          <table className="sc-table">
            <thead>
              <tr>
                <th>Salle</th>
                <th>Demandeur</th>
                <th>Date</th>
                <th>Créneau</th>
                <th>Motif</th>
                <th>Statut</th>
              </tr>
            </thead>
            <tbody>
              {filteredBookings.length === 0 ? (
                <tr>
                  <td colSpan={6} className="sc-empty-state">
                    Aucune réservation ne correspond aux filtres sélectionnés.
                  </td>
                </tr>
              ) : (
                filteredBookings.map((booking) => {
                  const statusKey = normalizeStatus(booking.status);
                  const meta = STATUS_META[statusKey] || STATUS_META.PENDING;
                  const facilityName =
                    booking.facility_name ?? booking.facilityName ?? booking.facility?.name ?? '—';
                  const userName = booking.user_name ?? booking.userName ?? booking.user?.name ?? '—';
                  const startTime = booking.start_time ?? booking.startTime ?? '';
                  const endTime = booking.end_time ?? booking.endTime ?? '';

                  return (
                    <tr key={booking.id}>
                      <td>
                        <strong>{facilityName}</strong>
                      </td>
                      <td>{userName}</td>
                      <td>{booking.date}</td>
                      <td>
                        {String(startTime).slice(0, 5)} – {String(endTime).slice(0, 5)}
                      </td>
                      <td>{booking.purpose || '—'}</td>
                      <td>
                        <span className={`sc-badge ${meta.badgeClass}`}>{meta.label}</span>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
