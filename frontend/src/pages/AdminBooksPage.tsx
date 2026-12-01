import { useEffect, useState, type FormEvent } from 'react'
import { api, errorMessage } from '../api/client'
import type { Book } from '../api/types'

const EMPTY = { title: '', author: '', price: '' }

export function AdminBooksPage() {
  const [books, setBooks] = useState<Book[]>([])
  const [form, setForm] = useState(EMPTY)
  const [editingId, setEditingId] = useState<number | null>(null)
  const [error, setError] = useState('')

  const load = () => api.get<Book[]>('/books').then((r) => setBooks(r.data))
  useEffect(() => {
    load().catch((e) => setError(errorMessage(e)))
  }, [])

  async function save(e: FormEvent) {
    e.preventDefault()
    setError('')
    const body = { ...form, price: Number(form.price) }
    try {
      if (editingId) await api.put(`/books/${editingId}`, body)
      else await api.post('/books', body)
      setForm(EMPTY)
      setEditingId(null)
      await load()
    } catch (err) {
      setError(errorMessage(err))
    }
  }

  async function remove(id: number) {
    if (!confirm('Delete this book?')) return
    try {
      await api.delete(`/books/${id}`)
      await load()
    } catch (err) {
      setError(errorMessage(err))
    }
  }

  function edit(b: Book) {
    setEditingId(b.id)
    setForm({ title: b.title, author: b.author, price: String(b.price) })
  }

  return (
    <>
      <h1>Manage Books <span className="badge badge-admin">ADMIN</span></h1>
      <form className="card inline-form" onSubmit={save}>
        <input placeholder="Title" value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} required />
        <input placeholder="Author" value={form.author} onChange={(e) => setForm({ ...form, author: e.target.value })} required />
        <input placeholder="Price" type="number" step="0.01" min="0" value={form.price} onChange={(e) => setForm({ ...form, price: e.target.value })} required />
        <button>{editingId ? 'Update' : 'Add book'}</button>
        {editingId && <button type="button" className="secondary" onClick={() => { setEditingId(null); setForm(EMPTY) }}>Cancel</button>}
      </form>
      {error && <p className="error">{error}</p>}
      <table>
        <thead><tr><th>#</th><th>Title</th><th>Author</th><th>Price</th><th></th></tr></thead>
        <tbody>
          {books.map((b) => (
            <tr key={b.id}>
              <td>{b.id}</td>
              <td>{b.title}</td>
              <td>{b.author}</td>
              <td>${Number(b.price).toFixed(2)}</td>
              <td className="actions">
                <button className="secondary" onClick={() => edit(b)}>Edit</button>
                <button className="danger" onClick={() => remove(b.id)}>Delete</button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}
