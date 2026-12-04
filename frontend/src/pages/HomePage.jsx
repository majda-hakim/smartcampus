import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import axios from 'axios';

const DEMO_FACILITIES = [
  {
    id: 1,
    name: 'Amphithéâtre Ibn Khaldoun',
    location: 'Bâtiment A - Rez-de-chaussée',
    capacity: 180,
    facility_type: 'Amphithéâtre',
    requires_approval: true,
    is_active: true,
    amenities: ['Vidéoprojecteur 4K', 'Sonorisation', 'Wi-Fi'],
  },
  {
    id: 2,
    name: 'Laboratoire DevOps & Cloud',
    location: 'Bloc Informatique - Salle B12',
    capacity: 32,
    facility_type: 'Laboratoire',
    requires_approval: true,
    is_active: true,
    amenities: ['32 Postes Linux', 'Fibre optique', 'Vidéoprojecteur'],
  },
  {
    id: 3,
    name: 'Salle Collaborative S1',
    location: 'Bibliothèque Universitaire - Niveau 2',
    capacity: 16,
    facility_type: 'Salle de réunion',
    requires_approval: false,
    is_active: true,
    amenities: ['Tableau blanc', 'Écran HDMI', 'Wi-Fi'],
  },
];

const DEMO_FACILITIES_KEY = 'smartcampus_demo_facilities';

function readDemoFacilities() {
  try {
    const raw = window.localStorage.getItem(DEMO_FACILITIES_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed) && parsed.length > 0) {
        return parsed.filter((f) => (f.is_active ?? f.isActive) !== false).slice(0, 6);
      }
    }
  } catch {
    // ignore corrupted localStorage
  }
  return DEMO_FACILITIES;
}

export default function HomePage() {
  const [healthStatus, setHealthStatus] = useState('Vérification...');
  const [facilities, setFacilities] = useState(DEMO_FACILITIES);
  const [usingDemoFacilities, setUsingDemoFacilities] = useState(false);

  useEffect(() => {
    let active = true;

    axios
      .get('/api/health')
      .then((res) => {
        if (active) setHealthStatus(res.data || 'OK');
      })
      .catch(() => {
        if (active) setHealthStatus('Hors ligne');
      });

    axios
      .get('/api/facilities')
      .then((res) => {
        if (active && Array.isArray(res.data) && res.data.length > 0) {
          setFacilities(res.data.filter((f) => (f.is_active ?? f.isActive) !== false).slice(0, 6));
          setUsingDemoFacilities(false);
        }
      })
      .catch(() => {
        if (active) {
          setFacilities(readDemoFacilities());
          setUsingDemoFacilities(true);
        }
      });

    return () => {
      active = false;
    };
  }, []);

  return (
    <div>
      <section className="sc-hero">
        <div>
          <span className="sc-hero-tag">Plateforme Universitaire · ENSA Khouribga</span>
          <h1>Réservez et administrez les espaces du campus sans conflit.</h1>
          <p>
            SmartCampus centralise la consultation des salles, la détection automatique des
            chevauchements horaires et le pilotage administratif des réservations universitaires.
          </p>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: '12px' }}>
            <Link to="/facilities" className="sc-btn sc-btn-primary">
              Explorer les salles
            </Link>
            <Link
              to="/dashboard"
              className="sc-btn sc-btn-secondary"
              style={{ backgroundColor: 'rgba(255,255,255,0.14)', color: '#fff', borderColor: 'rgba(255,255,255,0.28)' }}
            >
              Ouvrir le tableau de bord
            </Link>
            <Link
              to="/admin"
              className="sc-btn sc-btn-secondary"
              style={{ backgroundColor: 'rgba(255,255,255,0.08)', color: '#fff', borderColor: 'rgba(255,255,255,0.22)' }}
            >
              Espace administration
            </Link>
          </div>
        </div>

        <div className="sc-hero-panel">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '14px' }}>
            <span style={{ fontWeight: 700, fontSize: '0.95rem' }}>État de la plateforme</span>
            <span
              className="sc-badge"
              style={{
                backgroundColor: healthStatus === 'OK' ? 'rgba(74, 222, 128, 0.2)' : 'rgba(251, 191, 36, 0.2)',
                color: healthStatus === 'OK' ? '#bbf7d0' : '#fde68a',
              }}
            >
              API : {healthStatus}
            </span>
          </div>
          <div style={{ display: 'grid', gap: '10px', fontSize: '0.88rem', color: 'rgba(255,255,255,0.88)' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between' }}>
              <span>Créneaux disponibles</span>
              <strong>08h00 – 20h00 (pas 30 min)</strong>
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between' }}>
              <span>Durée maximale</span>
              <strong>8 heures / réservation</strong>
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between' }}>
              <span>Rôles pris en charge</span>
              <strong>Étudiant · Enseignant · Admin</strong>
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between' }}>
              <span>Base de données</span>
              <strong>PostgreSQL (campus_booking)</strong>
            </div>
          </div>
        </div>
      </section>

      <section style={{ marginBottom: '30px' }}>
        <div className="sc-page-header" style={{ marginBottom: '16px' }}>
          <div>
            <h2 className="sc-page-title" style={{ fontSize: '1.35rem' }}>
              Fonctionnalités clés de SmartCampus
            </h2>
            <p className="sc-page-subtitle">
              Une architecture modulaire adaptée aux besoins des étudiants, enseignants et administrateurs.
            </p>
          </div>
        </div>

        <div className="sc-grid-3">
          <article className="sc-card">
            <span className="sc-badge sc-badge-info" style={{ marginBottom: '10px' }}>
              Catalogue & Créneaux
            </span>
            <h3 className="sc-card-title" style={{ marginBottom: '8px' }}>
              Consultation & Disponibilités
            </h3>
            <p style={{ margin: 0, fontSize: '0.9rem', color: 'var(--sc-text-muted)' }}>
              Recherchez par type d&apos;espace, capacité ou équipement et visualisez les créneaux
              libres par tranches de 30 minutes.
            </p>
          </article>

          <article className="sc-card">
            <span className="sc-badge sc-badge-confirmed" style={{ marginBottom: '10px' }}>
              Fiabilité & Anti-conflit
            </span>
            <h3 className="sc-card-title" style={{ marginBottom: '8px' }}>
              Réservation Sécurisée
            </h3>
            <p style={{ margin: 0, fontSize: '0.9rem', color: 'var(--sc-text-muted)' }}>
              Vérification des conflits horaires, contrôle de la capacité d&apos;accueil et
              notifications par e-mail lors des changements de statut.
            </p>
          </article>

          <article className="sc-card">
            <span className="sc-badge sc-badge-pending" style={{ marginBottom: '10px' }}>
              Arbitrage & Statistiques
            </span>
            <h3 className="sc-card-title" style={{ marginBottom: '8px' }}>
              Administration & Dashboard
            </h3>
            <p style={{ margin: 0, fontSize: '0.9rem', color: 'var(--sc-text-muted)' }}>
              Traitez les demandes en attente (acceptation ou refus motivé), gérez l&apos;état
              des salles et suivez les indicateurs d&apos;occupation.
            </p>
          </article>
        </div>
      </section>

      <section style={{ marginBottom: '30px' }}>
        <div className="sc-page-header" style={{ marginBottom: '16px' }}>
          <div>
            <h2 className="sc-page-title" style={{ fontSize: '1.35rem' }}>
              Aperçu des espaces du campus
            </h2>
            <p className="sc-page-subtitle">
              {usingDemoFacilities
                ? 'Données de démonstration affichées en attendant la connexion complète du module Salles.'
                : 'Salles actives chargées depuis le serveur SmartCampus.'}
            </p>
          </div>
          <Link to="/facilities" className="sc-btn sc-btn-secondary sc-btn-sm">
            Voir tout le catalogue
          </Link>
        </div>

        <div className="sc-grid-3">
          {facilities.map((facility) => {
            const requiresApproval = facility.requires_approval ?? facility.requiresApproval;
            const facilityType = facility.facility_type ?? facility.facilityType ?? 'Espace';
            const amenities = Array.isArray(facility.amenities) ? facility.amenities : [];

            return (
              <article key={facility.id} className="sc-card" style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '8px' }}>
                  <span className="sc-badge sc-badge-info">{facilityType}</span>
                  <span className={`sc-badge ${requiresApproval ? 'sc-badge-pending' : 'sc-badge-confirmed'}`}>
                    {requiresApproval ? 'Validation requise' : 'Confirmation auto'}
                  </span>
                </div>
                <h3 className="sc-card-title">{facility.name}</h3>
                <p style={{ margin: 0, fontSize: '0.86rem', color: 'var(--sc-text-muted)' }}>
                  {facility.location} · Capacité : <strong>{facility.capacity} places</strong>
                </p>
                {amenities.length > 0 && (
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', marginTop: 'auto', paddingTop: '6px' }}>
                    {amenities.slice(0, 3).map((amenity) => (
                      <span
                        key={amenity}
                        style={{
                          fontSize: '0.75rem',
                          padding: '3px 8px',
                          borderRadius: '6px',
                          backgroundColor: 'var(--sc-bg-subtle)',
                          color: 'var(--sc-text-muted)',
                        }}
                      >
                        {amenity}
                      </span>
                    ))}
                  </div>
                )}
              </article>
            );
          })}
        </div>
      </section>

      <section className="sc-card">
        <div className="sc-card-header">
          <h2 className="sc-card-title">Cycle de vie d&apos;une réservation</h2>
          <span className="sc-badge sc-badge-info">Workflow officiel</span>
        </div>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '12px', alignItems: 'center', fontSize: '0.88rem' }}>
          <span className="sc-badge sc-badge-pending">PENDING (En attente)</span>
          <span aria-hidden="true">→</span>
          <span className="sc-badge sc-badge-confirmed">CONFIRMED (Acceptée)</span>
          <span style={{ color: 'var(--sc-text-muted)' }}>ou</span>
          <span className="sc-badge sc-badge-rejected">REJECTED (Refusée)</span>
          <span style={{ color: 'var(--sc-text-muted)' }}>ou</span>
          <span className="sc-badge sc-badge-cancelled">CANCELLED (Annulée)</span>
        </div>
      </section>
    </div>
  );
}
