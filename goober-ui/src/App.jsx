import { useAuth0 } from '@auth0/auth0-react'
import { useState, useEffect, useCallback } from 'react'
import './App.css'

// Use relative URL in dev (Vite proxy to :8080) or env for production
const API_BASE = (import.meta.env.VITE_API_URL || '').replace(/\/$/, '')

async function apiFetch(path, options = {}) {
  const token = options.token
  const headers = {
    'Content-Type': 'application/json',
    'X-Client': 'goober-ui',
    ...(token && token !== 'dev-no-auth' && { Authorization: `Bearer ${token}` }),
    ...options.headers,
  }
  const res = await fetch(`${API_BASE}${path}`, { ...options, headers })
  if (!res.ok) throw new Error(await res.text().catch(() => res.statusText))
  return res.json()
}

function RecordForm({ initialData, onSave, onCancel }) {
  const [json, setJson] = useState(initialData ? JSON.stringify(initialData, null, 2) : '{}')

  const handleSubmit = (e) => {
    e.preventDefault()
    try {
      const data = JSON.parse(json)
      onSave(data)
    } catch (err) {
      alert('Invalid JSON: ' + err.message)
    }
  }

  return (
    <form className="record-form" onSubmit={handleSubmit}>
      <label>
        <span>Data (JSON)</span>
        <textarea value={json} onChange={(e) => setJson(e.target.value)} rows={12} />
      </label>
      <div className="form-actions">
        <button type="submit" className="btn btn-primary">Save</button>
        <button type="button" className="btn btn-ghost" onClick={onCancel}>Cancel</button>
      </div>
    </form>
  )
}

function RecordsView({ token, showLogout }) {
  const [records, setRecords] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [search, setSearch] = useState('')
  const [includeDeleted, setIncludeDeleted] = useState(false)
  const [editing, setEditing] = useState(null)
  const [adding, setAdding] = useState(false)

  const loadRecords = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const params = new URLSearchParams({ limit: '50', offset: '0' })
      if (search) params.set('q', search)
      if (includeDeleted) params.set('includeDeleted', 'true')
      const data = await apiFetch(`/api/goobers?${params}`, { token })
      setRecords(data.data || [])
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }, [search, includeDeleted, token])

  useEffect(() => {
    const t = setTimeout(loadRecords, search ? 300 : 0)
    return () => clearTimeout(t)
  }, [loadRecords, search])

  const handleAdd = async (data) => {
    try {
      await apiFetch('/api/goobers', {
        method: 'POST',
        body: JSON.stringify({ data }),
        token,
      })
      setAdding(false)
      loadRecords()
    } catch (err) {
      alert(err.message)
    }
  }

  const handleUpdate = async (data) => {
    if (!editing) return
    try {
      await apiFetch(`/api/goobers/${editing.id}`, {
        method: 'PUT',
        body: JSON.stringify({ data }),
        token,
      })
      setEditing(null)
      loadRecords()
    } catch (err) {
      alert(err.message)
    }
  }

  const handleMarkForDeletion = async (id) => {
    try {
      await apiFetch(`/api/goobers/${id}`, { method: 'DELETE', token })
      loadRecords()
    } catch (err) {
      alert(err.message)
    }
  }

  return (
    <>
      <div className="records-view">
        <header className="view-header">
          <h1>Goober Records</h1>
          {showLogout && (
            <button className="btn btn-ghost" onClick={showLogout}>
              Log out
            </button>
          )}
        </header>

        <div className="toolbar">
          <input
            type="search"
            placeholder="Search in data..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            className="search-input"
          />
          <label className="checkbox">
            <input type="checkbox" checked={includeDeleted} onChange={(e) => setIncludeDeleted(e.target.checked)} />
            Show deleted
          </label>
          <button className="btn btn-primary" onClick={() => setAdding(true)}>Add item</button>
        </div>

        {error && <div className="error">{error}</div>}
        {loading && <div className="loading">Loading...</div>}

        {!loading && !error && (
          <div className="record-list">
            {records.map((r) => (
              <div key={r.id} className="record-card">
                <div className="record-id">{r.id}</div>
                <pre className="record-data">{JSON.stringify(r.data, null, 2)}</pre>
                <div className="record-meta">
                  {r.created_at && <span>Created: {new Date(r.created_at).toLocaleString()}</span>}
                  {r.deleted_at && <span className="deleted-badge">Marked for deletion</span>}
                </div>
                {!r.deleted_at && (
                  <div className="record-actions">
                    <button className="btn btn-sm" onClick={() => setEditing(r)}>Edit</button>
                    <button className="btn btn-sm btn-danger" onClick={() => handleMarkForDeletion(r.id)}>Mark for deletion</button>
                  </div>
                )}
              </div>
            ))}
          </div>
        )}
      </div>

      {adding && (
        <div className="modal">
          <div className="modal-content">
            <h2>Add item</h2>
            <RecordForm onSave={handleAdd} onCancel={() => setAdding(false)} />
          </div>
        </div>
      )}

      {editing && (
        <div className="modal">
          <div className="modal-content">
            <h2>Edit item</h2>
            <RecordForm
              initialData={editing.data}
              onSave={handleUpdate}
              onCancel={() => setEditing(null)}
            />
          </div>
        </div>
      )}
    </>
  )
}

export function AppWithAuth() {
  const { isAuthenticated, isLoading, error, loginWithRedirect, logout, getAccessTokenSilently } = useAuth0()
  const [token, setToken] = useState(null)

  useEffect(() => {
    if (isAuthenticated) {
      getAccessTokenSilently().then(setToken).catch(() => setToken(null))
    }
  }, [isAuthenticated, getAccessTokenSilently])

  if (isLoading) {
    return (
      <div className="app-loading">
        <div className="spinner" />
        <p>Loading...</p>
      </div>
    )
  }

  if (error) {
    return (
      <div className="app-error">
        <h1>Auth error</h1>
        <p>{error.message}</p>
      </div>
    )
  }

  if (!isAuthenticated) {
    return (
      <div className="login-screen">
        <div className="login-card">
          <h1>Goober UI</h1>
          <p>Manage your goober records with OAuth authentication.</p>
          <button className="btn btn-primary" onClick={() => loginWithRedirect()}>Log in</button>
        </div>
      </div>
    )
  }

  return (
    <RecordsView
      token={token}
      showLogout={() => logout({ logoutParams: { returnTo: window.location.origin } })}
    />
  )
}

export function AppDev() {
  return <RecordsView token="dev-no-auth" showLogout={null} />
}
