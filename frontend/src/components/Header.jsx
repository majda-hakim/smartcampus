/* eslint-disable react/prop-types */
import { useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { useTheme } from '../context/ThemeContext';

function readStoredUser() {
  try {
    const raw = window.localStorage.getItem('user');
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export default function Header({ user: propUser, onLogout }) {
  const { isDark, toggleTheme } = useTheme();
  const [mobileOpen, setMobileOpen] = useState(false);
  const navigate = useNavigate();

  const currentUser = propUser ?? readStoredUser();
  const role = currentUser?.role ? String(currentUser.role).toUpperCase() : null;
  const isAdmin = role === 'ADMIN';
  const showAdminLink = !currentUser || isAdmin;

  const handleLogout = () => {
    if (typeof onLogout === 'function') {
      onLogout();
    } else {
      window.localStorage.removeItem('token');
      window.localStorage.removeItem('jwtToken');
      window.localStorage.removeItem('user');
    }
    setMobileOpen(false);
    navigate('/');
  };

  const navItems = [
    { to: '/', label: 'Accueil', end: true },
    { to: '/facilities', label: 'Salles' },
    { to: '/bookings', label: 'Réservations' },
    { to: '/dashboard', label: 'Tableau de bord' },
    ...(showAdminLink ? [{ to: '/admin', label: 'Administration' }] : []),
  ];

  return (
    <header className="sc-header">
      <div className="sc-header-inner">
        <Link to="/" className="sc-brand" onClick={() => setMobileOpen(false)}>
          <span className="sc-brand-mark" aria-hidden="true">
            SC
          </span>
          <span>
            SmartCampus
            <span className="sc-brand-sub">ENSA Khouribga</span>
          </span>
        </Link>

        <nav className="sc-nav" aria-label="Navigation principale">
          {navItems.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) => `sc-nav-link${isActive ? ' active' : ''}`}
            >
              {item.label}
            </NavLink>
          ))}
        </nav>

        <div className="sc-header-actions">
          <button
            type="button"
            className="sc-theme-toggle"
            onClick={toggleTheme}
            aria-label={isDark ? 'Activer le thème clair' : 'Activer le thème sombre'}
            title={isDark ? 'Passer en mode clair' : 'Passer en mode sombre'}
          >
            <span aria-hidden="true">{isDark ? '☀' : '☾'}</span>
            <span>{isDark ? 'Clair' : 'Sombre'}</span>
          </button>

          {currentUser ? (
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <span className="sc-badge sc-badge-info" title={currentUser.email || ''}>
                {currentUser.name || currentUser.email}
                {role ? ` · ${role}` : ''}
              </span>
              <button
                type="button"
                className="sc-btn sc-btn-secondary sc-btn-sm"
                onClick={handleLogout}
              >
                Déconnexion
              </button>
            </div>
          ) : (
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <Link to="/login" className="sc-btn sc-btn-secondary sc-btn-sm">
                Connexion
              </Link>
              <Link to="/register" className="sc-btn sc-btn-primary sc-btn-sm">
                Inscription
              </Link>
            </div>
          )}

          <button
            type="button"
            className="sc-menu-toggle"
            aria-expanded={mobileOpen}
            aria-label="Ouvrir le menu"
            onClick={() => setMobileOpen((prev) => !prev)}
          >
            {mobileOpen ? '✕' : '☰'}
          </button>
        </div>
      </div>

      {mobileOpen && (
        <nav className="sc-mobile-drawer" aria-label="Navigation mobile">
          {navItems.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              onClick={() => setMobileOpen(false)}
              className={({ isActive }) => `sc-nav-link${isActive ? ' active' : ''}`}
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
      )}
    </header>
  );
}
