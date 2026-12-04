/* eslint-disable react/prop-types */
import { BrowserRouter, Link, Navigate, Route, Routes } from 'react-router-dom';
import { ThemeProvider } from './context/ThemeContext';
import Header from './components/Header';
import HomePage from './pages/HomePage';
import DashboardPage from './pages/DashboardPage';
import AdminPage from './pages/AdminPage';

function PendingModulePage({ title, owner }) {
  return (
    <div className="sc-card" style={{ maxWidth: '620px', margin: '36px auto', textAlign: 'center' }}>
      <span className="sc-badge sc-badge-info" style={{ marginBottom: '12px' }}>
        {owner}
      </span>
      <h1 className="sc-page-title" style={{ fontSize: '1.45rem', marginBottom: '10px' }}>
        {title}
      </h1>
      <p style={{ color: 'var(--sc-text-muted)', marginBottom: '20px' }}>
        Cette page sera branchée automatiquement lors du merge de la branche applicative correspondante.
      </p>
      <div style={{ display: 'flex', justifyContent: 'center', gap: '10px', flexWrap: 'wrap' }}>
        <Link to="/" className="sc-btn sc-btn-primary">
          Retour à l&apos;accueil
        </Link>
        <Link to="/dashboard" className="sc-btn sc-btn-secondary">
          Tableau de bord
        </Link>
      </div>
    </div>
  );
}

export function App() {
  return (
    <ThemeProvider>
      <BrowserRouter>
        <div className="sc-app-shell">
          <Header />
          <main className="sc-main">
            <Routes>
              <Route path="/" element={<HomePage />} />
              <Route path="/dashboard" element={<DashboardPage />} />
              <Route path="/admin" element={<AdminPage />} />
              <Route
                path="/facilities"
                element={<PendingModulePage title="Catalogue des Salles" owner="Module Personne 2" />}
              />
              <Route
                path="/bookings"
                element={<PendingModulePage title="Gestion des Réservations" owner="Module Personne 3" />}
              />
              <Route
                path="/login"
                element={<PendingModulePage title="Connexion SmartCampus" owner="Module Personne 1" />}
              />
              <Route
                path="/register"
                element={<PendingModulePage title="Inscription SmartCampus" owner="Module Personne 1" />}
              />
              <Route path="*" element={<Navigate to="/" replace />} />
            </Routes>
          </main>
        </div>
      </BrowserRouter>
    </ThemeProvider>
  );
}

export default App;
