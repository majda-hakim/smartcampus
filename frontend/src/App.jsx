import { useState } from 'react'
import axios from 'axios'

function App() {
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

      <button onClick={testBackend}>
        Tester le backend
      </button>

      <p>Backend : {status}</p>
    </div>
  )
}

export default App