/* eslint-disable react-refresh/only-export-components, react/prop-types --
   Ce module regroupe volontairement le contexte, le hook useAuth, le client
   HTTP partagé et le garde de routes de l'authentification. */
/**
 * AuthContext — session utilisateur SmartCampus
 * ==============================================
 *  - Stocke le JWT dans localStorage et l'ajoute à chaque requête (client `api`).
 *  - Recharge le profil (/api/auth/me) au démarrage de l'application.
 *  - Déconnecte automatiquement à l'expiration du token ou sur une réponse 401.
 *  - Synchronise la session entre plusieurs onglets.
 *  - Fournit <ProtectedRoute roles={[...]}> pour protéger les routes.
 */
import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import axios from 'axios'

export const TOKEN_KEY = 'token'
const UNAUTHORIZED_EVENT = 'smartcampus:unauthorized'

export const ROLES = Object.freeze({
  STUDENT: 'student',
  FACULTY: 'faculty',
  ADMIN: 'admin',
})

// ── Client HTTP partagé ─────────────────────────────────────────────────────
// En dev, Vite redirige /api vers le backend (voir vite.config.js).
export const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || '/api',
  headers: { 'Content-Type': 'application/json' },
  timeout: 15000,
})

api.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status
    const data = error.response?.data

    error.displayMessage = extractErrorMessage(error)
    error.fieldErrors = data?.details && typeof data.details === 'object' ? data.details : {}

    // Token refusé par le serveur alors qu'on en avait un : session expirée.
    const isAuthCall = /\/auth\/(login|register)$/.test(error.config?.url || '')
    if (status === 401 && !isAuthCall && localStorage.getItem(TOKEN_KEY)) {
      window.dispatchEvent(new Event(UNAUTHORIZED_EVENT))
    }
    return Promise.reject(error)
  }
)

function extractErrorMessage(error) {
  if (error.code === 'ECONNABORTED') return 'Le serveur met trop de temps à répondre. Réessayez.'
  if (!error.response) return 'Impossible de joindre le serveur. Vérifiez votre connexion.'
  const { status, data } = error.response
  if (data?.message) return data.message
  if (status >= 500) return 'Erreur interne du serveur. Réessayez plus tard.'
  return 'Une erreur est survenue.'
}

// ── Utilitaires JWT (lecture seule, la signature est vérifiée côté serveur) ─
function decodeJwt(token) {
  try {
    const payload = token.split('.')[1]
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'))
    return JSON.parse(json)
  } catch {
    return null
  }
}

function getTokenExpiry(token) {
  const exp = decodeJwt(token)?.exp
  return typeof exp === 'number' ? exp * 1000 : null
}

function isTokenValid(token) {
  if (!token) return false
  const expiry = getTokenExpiry(token)
  return expiry !== null && expiry > Date.now()
}

function readStoredToken() {
  const token = localStorage.getItem(TOKEN_KEY)
  if (isTokenValid(token)) return token
  if (token) localStorage.removeItem(TOKEN_KEY)
  return null
}

// ── Contexte ────────────────────────────────────────────────────────────────
const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const [token, setToken] = useState(readStoredToken)
  const [user, setUser] = useState(null)
  const [loading, setLoading] = useState(() => readStoredToken() !== null)
  const [sessionExpired, setSessionExpired] = useState(false)

  const saveSession = useCallback((authData) => {
    localStorage.setItem(TOKEN_KEY, authData.token)
    setToken(authData.token)
    setUser(authData.user)
    setSessionExpired(false)
    return authData.user
  }, [])

  const clearSession = useCallback((expired = false) => {
    localStorage.removeItem(TOKEN_KEY)
    setToken(null)
    setUser(null)
    setLoading(false)
    setSessionExpired(expired)
  }, [])

  // Chargement du profil quand un token est présent mais l'utilisateur inconnu
  // (démarrage de l'application, connexion dans un autre onglet).
  useEffect(() => {
    if (!token || user) return
    let cancelled = false
    setLoading(true)
    api.get('/auth/me')
      .then(({ data }) => { if (!cancelled) setUser(data.data) })
      .catch((err) => {
        if (cancelled) return
        if (err.response?.status === 401 || err.response?.status === 404) clearSession(true)
      })
      .finally(() => { if (!cancelled) setLoading(false) })
    return () => { cancelled = true }
  }, [token, user, clearSession])

  // Déconnexion automatique à l'expiration du token.
  useEffect(() => {
    if (!token) return
    const expiry = getTokenExpiry(token)
    if (!expiry) return
    const delay = expiry - Date.now()
    if (delay <= 0) { clearSession(true); return }
    // setTimeout est limité à ~24,8 jours
    const timer = setTimeout(() => clearSession(true), Math.min(delay, 2 ** 31 - 1))
    return () => clearTimeout(timer)
  }, [token, clearSession])

  // Réponse 401 reçue n'importe où dans l'application.
  useEffect(() => {
    const onUnauthorized = () => clearSession(true)
    window.addEventListener(UNAUTHORIZED_EVENT, onUnauthorized)
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, onUnauthorized)
  }, [clearSession])

  // Synchronisation entre onglets.
  useEffect(() => {
    const onStorage = (e) => {
      if (e.key !== TOKEN_KEY) return
      if (!isTokenValid(e.newValue)) {
        clearSession(false)
      } else if (e.newValue !== token) {
        setUser(null)
        setToken(e.newValue)
      }
    }
    window.addEventListener('storage', onStorage)
    return () => window.removeEventListener('storage', onStorage)
  }, [token, clearSession])

  // ── Actions ───────────────────────────────────────────────────────────────
  const login = useCallback(async (email, password) => {
    const { data } = await api.post('/auth/login', { email: email.trim(), password })
    return saveSession(data.data)
  }, [saveSession])

  const register = useCallback(async (payload, adminSecret) => {
    const headers = adminSecret ? { 'x-admin-secret': adminSecret } : undefined
    const { data } = await api.post('/auth/register', payload, { headers })
    return saveSession(data.data)
  }, [saveSession])

  const logout = useCallback(async () => {
    try {
      if (localStorage.getItem(TOKEN_KEY)) await api.post('/auth/logout')
    } catch {
      // La déconnexion locale doit réussir même si le serveur est injoignable.
    } finally {
      clearSession(false)
    }
  }, [clearSession])

  const refreshUser = useCallback(async () => {
    const { data } = await api.get('/auth/me')
    setUser(data.data)
    return data.data
  }, [])

  /** payload : { name, student_id, department, current_password, new_password } */
  const updateProfile = useCallback(async (payload) => {
    const { data } = await api.put('/auth/profile', payload)
    setUser(data.data)
    return data.data
  }, [])

  /** Mise à jour locale (sans appel serveur). */
  const updateUser = useCallback((partial) => {
    setUser((prev) => (prev ? { ...prev, ...partial } : prev))
  }, [])

  const hasRole = useCallback((...roles) => {
    const wanted = roles.flat().map((r) => String(r).toLowerCase())
    return !!user && wanted.includes(user.role)
  }, [user])

  const value = useMemo(() => ({
    user,
    token,
    loading,
    sessionExpired,
    isAuthenticated: !!user,
    isAdmin: user?.role === ROLES.ADMIN,
    isFaculty: user?.role === ROLES.FACULTY,
    isStudent: user?.role === ROLES.STUDENT,
    hasRole,
    login,
    register,
    logout,
    refreshUser,
    updateProfile,
    updateUser,
  }), [user, token, loading, sessionExpired, hasRole, login, register, logout,
       refreshUser, updateProfile, updateUser])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth doit être utilisé à l\'intérieur de <AuthProvider>')
  return ctx
}

// ── Protection des routes ───────────────────────────────────────────────────
/**
 * <ProtectedRoute>                    : utilisateur connecté requis
 * <ProtectedRoute roles={['admin']}>  : rôle(s) requis
 */
export function ProtectedRoute({ children, roles, redirectTo = '/login', fallback = '/' }) {
  const { user, loading, hasRole } = useAuth()
  const location = useLocation()

  if (loading) {
    return (
      <div role="status" aria-live="polite"
        style={{ minHeight: '60vh', display: 'grid', placeItems: 'center', color: '#64748b' }}>
        Chargement de la session…
      </div>
    )
  }
  if (!user) return <Navigate to={redirectTo} replace state={{ from: location }} />
  if (roles?.length && !hasRole(roles)) return <Navigate to={fallback} replace />
  return children
}

export default AuthContext
