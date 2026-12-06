import { useState } from 'react'
import { BrowserRouter, Link, Navigate, Route, Routes } from 'react-router-dom'
import axios from 'axios'
import { AuthProvider, ProtectedRoute, useAuth } from './context/AuthContext'
import LoginPage from './pages/LoginPage'
import RegisterPage from './pages/RegisterPage'
import FacilitiesPage from './pages/FacilitiesPage'
import BookingPage from './pages/BookingPage'
import BookingHistory from './components/BookingHistory'

const ROLE_LABELS = { student: 'Étudiant', faculty: 'Enseignant', admin: 'Administrateur' }

function Home() {
  const { user, logout } = useAuth()
  const [status, setStatus] = useState('Non testé')

  const testBackend = async () => {
    try {
      const response = await axios.get('/api/health')
      setStatus(response.data)
    } catch {
      setStatus('Erreur de connexion')
    }
  }

  return (
    <div>
      <h1>SmartCampus</h1>
      <p>Campus Facility Booking System</p>

      <p>
        Connecté en tant que <strong>{user.name}</strong> ({user.email}) —{' '}
        {ROLE_LABELS[user.role] || user.role}
      </p>
      <p><Link to="/facilities">Consulter les salles et disponibilités</Link></p>
      <p><Link to="/bookings">{user.role === 'admin' ? 'Voir toutes les réservations' : 'Mes réservations'}</Link></p>
      <button onClick={logout}>Se déconnecter</button>

      <hr />

      <button onClick={testBackend}>
        Tester le backend
      </button>

      <p>Backend : {status}</p>
    </div>
  )
}

function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/" element={<ProtectedRoute><Home /></ProtectedRoute>} />
          <Route path="/facilities" element={<ProtectedRoute><FacilitiesPage /></ProtectedRoute>} />
          <Route path="/book/:facilityId" element={<ProtectedRoute><BookingPage /></ProtectedRoute>} />
          <Route path="/bookings" element={<ProtectedRoute><BookingHistory /></ProtectedRoute>} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  )
}

export default App
