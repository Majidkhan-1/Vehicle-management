import { useEffect, useMemo, useState, type FormEvent } from 'react'
import './App.css'

interface Vehicle {
  id: number
  registration: string
  make: string
  model: string
  year: number
  color: string
  owner: string
}

interface VehicleForm {
  registration: string
  make: string
  model: string
  year: string
  color: string
  owner: string
}

const emptyForm: VehicleForm = {
  registration: '',
  make: '',
  model: '',
  year: '',
  color: '',
  owner: '',
}

async function request<T>(url: string, options?: RequestInit): Promise<T> {
  const response = await fetch(url, {
    ...options,
    headers: {
      ...(options?.body ? { 'Content-Type': 'application/json' } : {}),
      ...options?.headers,
    },
  })

  if (!response.ok) {
    let message = `Request failed (${response.status})`
    try {
      const body: unknown = await response.json()
      if (typeof body === 'object' && body !== null && 'error' in body
        && typeof body.error === 'string') {
        message = body.error
      }
    } catch {
      // Use the HTTP status message when the server does not return JSON.
    }
    throw new Error(message)
  }

  if (response.status === 204) {
    return undefined as T
  }
  return response.json() as Promise<T>
}

function App() {
  const [vehicles, setVehicles] = useState<Vehicle[]>([])
  const [search, setSearch] = useState('')
  const [form, setForm] = useState<VehicleForm>(emptyForm)
  const [editingId, setEditingId] = useState<number | null>(null)
  const [formOpen, setFormOpen] = useState(false)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    request<Vehicle[]>('/api/vehicles')
      .then(setVehicles)
      .catch((cause: unknown) => setError(
        cause instanceof Error ? cause.message : 'Could not load vehicles.',
      ))
      .finally(() => setLoading(false))
  }, [])

  const filteredVehicles = useMemo(() => {
    const query = search.trim().toLowerCase()
    if (!query) return vehicles
    return vehicles.filter((vehicle) =>
      [
        vehicle.registration,
        vehicle.make,
        vehicle.model,
        vehicle.color,
        vehicle.owner,
        String(vehicle.year),
      ].some((value) => value.toLowerCase().includes(query)),
    )
  }, [search, vehicles])

  function openAddForm() {
    setEditingId(null)
    setForm(emptyForm)
    setError('')
    setFormOpen(true)
  }

  function openEditForm(vehicle: Vehicle) {
    setEditingId(vehicle.id)
    setForm({
      registration: vehicle.registration,
      make: vehicle.make,
      model: vehicle.model,
      year: String(vehicle.year),
      color: vehicle.color,
      owner: vehicle.owner,
    })
    setError('')
    setFormOpen(true)
  }

  function closeForm() {
    setFormOpen(false)
    setEditingId(null)
    setError('')
  }

  async function saveVehicle(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setSaving(true)
    setError('')
    const payload = { ...form, year: Number(form.year) }

    try {
      const saved = await request<Vehicle>(
        editingId === null ? '/api/vehicles' : `/api/vehicles/${editingId}`,
        {
          method: editingId === null ? 'POST' : 'PUT',
          body: JSON.stringify(payload),
        },
      )
      setVehicles((current) => editingId === null
        ? [...current, saved]
        : current.map((vehicle) => vehicle.id === saved.id ? saved : vehicle))
      closeForm()
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not save vehicle.')
    } finally {
      setSaving(false)
    }
  }

  async function deleteVehicle(vehicle: Vehicle) {
    if (!window.confirm(`Delete ${vehicle.make} ${vehicle.model} (${vehicle.registration})?`)) {
      return
    }
    setError('')
    try {
      await request<void>(`/api/vehicles/${vehicle.id}`, { method: 'DELETE' })
      setVehicles((current) => current.filter((item) => item.id !== vehicle.id))
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not delete vehicle.')
    }
  }

  return (
    <main className="app-shell">
      <header className="topbar">
        <a className="brand" href="/" aria-label="Fleetwise home">
          <span className="brand-mark">F</span>
          <span>fleetwise<span className="brand-dot">.</span></span>
        </a>
        <span className="topbar-label">VEHICLE MANAGEMENT</span>
        <span className="connection-status"><span /> System online</span>
      </header>

      <section className="page-content">
        <div className="page-heading">
          <div>
            <p className="eyebrow">FLEET OVERVIEW</p>
            <h1>Your vehicles</h1>
            <p className="subtitle">Manage your fleet, owners and vehicle details in one place.</p>
          </div>
          <button className="primary-button" onClick={openAddForm} type="button">
            <span className="button-plus">+</span> Add vehicle
          </button>
        </div>

        <section className="summary-card" aria-label="Fleet summary">
          <div className="summary-icon" aria-hidden="true">V</div>
          <div>
            <p className="summary-label">TOTAL VEHICLES</p>
            <p className="summary-value">{vehicles.length}</p>
          </div>
          <div className="summary-note">Registered in your fleet</div>
        </section>

        <section className="fleet-panel">
          <div className="panel-heading">
            <div>
              <h2>Vehicle list</h2>
              <p>{filteredVehicles.length} {filteredVehicles.length === 1 ? 'vehicle' : 'vehicles'}</p>
            </div>
            <label className="search-box">
              <span aria-hidden="true">⌕</span>
              <input
                aria-label="Search vehicles"
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Search vehicles..."
                value={search}
              />
              <kbd>/</kbd>
            </label>
          </div>

          {error && !formOpen && <div className="notice error-notice" role="alert">{error}</div>}

          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>VEHICLE</th>
                  <th>REGISTRATION</th>
                  <th>YEAR</th>
                  <th>COLOR</th>
                  <th>OWNER</th>
                  <th><span className="visually-hidden">Actions</span></th>
                </tr>
              </thead>
              <tbody>
                {loading ? (
                  <tr><td className="empty-state" colSpan={6}>Loading vehicles...</td></tr>
                ) : filteredVehicles.length === 0 ? (
                  <tr>
                    <td className="empty-state" colSpan={6}>
                      {vehicles.length === 0
                        ? 'No vehicles yet. Add your first vehicle to get started.'
                        : 'No vehicles match your search.'}
                    </td>
                  </tr>
                ) : filteredVehicles.map((vehicle) => (
                  <tr key={vehicle.id}>
                    <td>
                      <div className="vehicle-name">
                        <span className="vehicle-avatar">{vehicle.make.slice(0, 1).toUpperCase()}</span>
                        <span>
                          <strong>{vehicle.make} {vehicle.model}</strong>
                          <small>{vehicle.make}</small>
                        </span>
                      </div>
                    </td>
                    <td><span className="registration">{vehicle.registration}</span></td>
                    <td>{vehicle.year}</td>
                    <td><span className="color-cell"><span className="color-dot" />{vehicle.color}</span></td>
                    <td>{vehicle.owner}</td>
                    <td>
                      <div className="row-actions">
                        <button aria-label={`Edit ${vehicle.registration}`} onClick={() => openEditForm(vehicle)} type="button">
                          Edit
                        </button>
                        <button aria-label={`Delete ${vehicle.registration}`} className="delete-action" onClick={() => void deleteVehicle(vehicle)} type="button">
                          Delete
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
        <footer className="page-footer">Fleetwise <span>·</span> Vehicle management made simple</footer>
      </section>

      {formOpen && (
        <div className="modal-backdrop" onMouseDown={(event) => {
          if (event.target === event.currentTarget) closeForm()
        }}>
          <section aria-labelledby="form-title" aria-modal="true" className="vehicle-modal" role="dialog">
            <div className="modal-heading">
              <div>
                <p className="eyebrow">{editingId === null ? 'NEW ENTRY' : 'VEHICLE DETAILS'}</p>
                <h2 id="form-title">{editingId === null ? 'Add a vehicle' : 'Edit vehicle'}</h2>
              </div>
              <button aria-label="Close dialog" className="close-button" onClick={closeForm} type="button">×</button>
            </div>
            <form onSubmit={(event) => void saveVehicle(event)}>
              <div className="form-grid">
                <label>
                  Registration number
                  <input autoFocus maxLength={20} onChange={(event) => setForm({ ...form, registration: event.target.value })} required value={form.registration} />
                </label>
                <label>
                  Owner name
                  <input maxLength={80} onChange={(event) => setForm({ ...form, owner: event.target.value })} required value={form.owner} />
                </label>
                <label>
                  Make
                  <input maxLength={60} onChange={(event) => setForm({ ...form, make: event.target.value })} placeholder="e.g. Toyota" required value={form.make} />
                </label>
                <label>
                  Model
                  <input maxLength={60} onChange={(event) => setForm({ ...form, model: event.target.value })} placeholder="e.g. Corolla" required value={form.model} />
                </label>
                <label>
                  Year
                  <input max={2100} min={1886} onChange={(event) => setForm({ ...form, year: event.target.value })} required type="number" value={form.year} />
                </label>
                <label>
                  Color
                  <input maxLength={40} onChange={(event) => setForm({ ...form, color: event.target.value })} required value={form.color} />
                </label>
              </div>
              {error && <div className="notice error-notice" role="alert">{error}</div>}
              <div className="form-actions">
                <button className="secondary-button" onClick={closeForm} type="button">Cancel</button>
                <button className="primary-button" disabled={saving} type="submit">
                  {saving ? 'Saving...' : editingId === null ? 'Add vehicle' : 'Save changes'}
                </button>
              </div>
            </form>
          </section>
        </div>
      )}
    </main>
  )
}

export default App
