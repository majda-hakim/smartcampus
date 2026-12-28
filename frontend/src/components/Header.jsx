/**
 * En-tête global unique de SmartCampus (toutes les pages : connexion, salles,
 * réservations, accueil, tableau de bord, administration).
 * Navigation selon l'état de connexion et le rôle (lien Administration réservé
 * aux administrateurs), bouton de thème, menu mobile (fermé par Échap,
 * changement de page ou clic sur un lien).
 * Styles : section « En-tête global » de index.css.
 */
import { useCallback, useEffect, useState } from 'react'
import { Link, NavLink, useLocation, useNavigate } from 'react-router-dom'
import { api, useAuth } from '../context/AuthContext'
import { useLocale } from '../context/LocaleContext'
import ThemeToggle from './ThemeToggle'

const svgProps = { width: 20, height: 20, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor',
  strokeWidth: 2, strokeLinecap: 'round', strokeLinejoin: 'round', 'aria-hidden': true }

export default function Header() {
  const { user, isAdmin, logout, loading } = useAuth()
  const { locale, setLocale, t } = useLocale()
  const [open, setOpen] = useState(false)
  const [noticeOpen, setNoticeOpen] = useState(false)
  const [notifications, setNotifications] = useState({ data: [], unread_count: 0, error: false })
  const navigate = useNavigate()
  const location = useLocation()

  const loadNotifications = useCallback(async () => {
    if (!user) return
    try {
      const { data } = await api.get('/notifications')
      setNotifications({ ...data, error: false })
    } catch {
      setNotifications((previous) => ({ ...previous, error: true }))
    }
  }, [user])

  useEffect(() => {
    if (!user) {
      setNotifications({ data: [], unread_count: 0, error: false })
      return
    }
    loadNotifications()
  }, [user, loadNotifications])

  const openNotifications = () => {
    const next = !noticeOpen
    setNoticeOpen(next)
    if (next) loadNotifications()
  }

  const visitNotification = async (notification) => {
    try {
      await api.patch(`/notifications/${notification.id}/read`)
      setNotifications((previous) => ({
        ...previous,
        unread_count: notification.read_at ? previous.unread_count : Math.max(0, previous.unread_count - 1),
        data: previous.data.map((item) => item.id === notification.id
          ? { ...item, read_at: item.read_at || new Date().toISOString() }
          : item),
      }))
    } catch {
      setNotifications((previous) => ({ ...previous, error: true }))
      return
    }
    setNoticeOpen(false)
    navigate('/bookings')
  }

  // Ferme le menu mobile à chaque changement de page.
  useEffect(() => { setOpen(false) }, [location.pathname])

  useEffect(() => {
    if (!open) return undefined
    const onKey = (e) => { if (e.key === 'Escape') setOpen(false) }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [open])

  const handleLogout = async () => {
    setOpen(false)
    await logout()
    navigate('/login', { replace: true })
  }

  // Pendant la restauration de la session, seuls les liens publics sont affichés.
  const items = user
    ? [
        { to: '/', label: t('home'), end: true },
        { to: '/facilities', label: t('rooms') },
        { to: '/bookings', label: isAdmin ? t('allBookings') : t('bookings') },
        { to: '/dashboard', label: t('dashboard') },
        ...(isAdmin ? [{ to: '/admin', label: t('admin') }] : []),
        { to: '/profile', label: t('profile') },
      ]
    : [{ to: '/', label: t('home'), end: true }, { to: '/facilities', label: t('rooms') }]

  const initials = (user?.name || '?').split(/\s+/).map((p) => p[0]).slice(0, 2).join('').toUpperCase()
  const navCls = ({ isActive }) => `sh-nav-link${isActive ? ' is-active' : ''}`

  return (
    <header className="sh-top">
      <div className="sh-top-in">
        <Link to="/" className="sh-logo">
          <span className="sh-logo-mark">
            <svg {...svgProps}><path d="M22 10 12 5 2 10l10 5 10-5Z"/><path d="M6 12v5c3 3 9 3 12 0v-5"/></svg>
          </span>
          <span className="sh-logo-txt"><b>SmartCampus</b><small>ENSA Khouribga</small></span>
        </Link>

        <nav id="sh-nav" className={`sh-nav${open ? ' is-open' : ''}`} aria-label="Navigation principale">
          {items.map((item) => (
            <NavLink key={item.to} to={item.to} end={item.end} className={navCls}>{item.label}</NavLink>
          ))}
          <div className="sh-nav-mobile-extra">
            {loading ? null : user ? (
              <button type="button" className="sh-hbtn" onClick={handleLogout}>{t('logout')}</button>
            ) : (
              <>
                <Link to="/login" className="sh-hbtn">{t('login')}</Link>
                <Link to="/register" className="sh-hbtn sh-hbtn-gold">{t('register')}</Link>
              </>
            )}
          </div>
        </nav>

        <div className="sh-top-actions">
          <ThemeToggle />
          <button type="button" className="sh-hicon" onClick={() => setLocale(locale === 'fr' ? 'ar' : 'fr')}
            aria-label={t('language')} title={t('language')}>{locale === 'fr' ? 'ع' : 'FR'}</button>
          {user && (
            <div className="sh-notice-wrap">
              <button type="button" className="sh-hicon sh-notice-button" onClick={openNotifications}
                aria-label={`${t('notifications')} (${notifications.unread_count})`} aria-expanded={noticeOpen}>
                <svg {...svgProps}><path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9"/><path d="M10 21h4"/></svg>
                {notifications.unread_count > 0 && <span className="sh-notice-count">{notifications.unread_count}</span>}
              </button>
              {noticeOpen && (
                <div className="sh-notice-popover" role="region" aria-label={t('notifications')}>
                  <strong>{t('notifications')}</strong>
                  {notifications.error && <p role="status">{t('notificationsUnavailable')}</p>}
                  {notifications.data.length === 0 ? <p>{t('noNotifications')}</p> : notifications.data.map((item) => (
                    <button key={item.id} type="button" className={`sh-notice-item${item.read_at ? '' : ' is-unread'}`}
                      onClick={() => visitNotification(item)}>
                      <b>{item.title}</b><span>{item.message}</span>
                    </button>
                  ))}
                </div>
              )}
            </div>
          )}
          {loading ? null : user ? (
            <div className="sh-user">
              <span className="sh-avatar" aria-hidden="true">{initials}</span>
              <span className="sh-user-txt">{user.name}<small>{t(user.role === 'admin' ? 'administrator' : user.role)}</small></span>
              <button type="button" className="sh-hbtn sh-hide-mobile" onClick={handleLogout}>{t('logout')}</button>
            </div>
          ) : (
            <div className="sh-user sh-hide-mobile">
              <Link to="/login" className="sh-hbtn">{t('login')}</Link>
              <Link to="/register" className="sh-hbtn sh-hbtn-gold">{t('register')}</Link>
            </div>
          )}
          <button
            type="button"
            className="sh-hicon sh-burger"
            aria-label={open ? 'Fermer le menu' : 'Ouvrir le menu'}
            aria-expanded={open}
            aria-controls="sh-nav"
            onClick={() => setOpen((o) => !o)}
          >
            {open
              ? <svg {...svgProps}><path d="M18 6 6 18M6 6l12 12"/></svg>
              : <svg {...svgProps}><path d="M3 6h18M3 12h18M3 18h18"/></svg>}
          </button>
        </div>
      </div>
    </header>
  )
}
