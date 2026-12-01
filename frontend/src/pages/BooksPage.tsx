import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api, errorMessage } from '../api/client'
import type { Book } from '../api/types'
import { useAuth } from '../auth/AuthContext'

/** Public page: anyone can browse. Ordering needs the USER role. */
export function BooksPage() {
  const { hasRole } = useAuth()
  const [books, setBooks] = useState<Book[]>([])
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    api.get<Book[]>('/books').then((r) => setBooks(r.data)).catch((e) => setError(errorMessage(e)))
  }, [])

  async function order(book: Book) {
    setMessage('')
    setError('')
    try {
      await api.post('/orders', { bookId: book.id, quantity: 1 })
      setMessage(`Ordered "${book.title}". See My Orders.`)
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  return (
    <>
      <h1>Books</h1>
      {message && <p className="success">{message}</p>}
      {error && <p className="error">{error}</p>}
      <div className="grid">
        {books.map((b) => (
          <div key={b.id} className="card book">
            <h3>{b.title}</h3>
            <p className="muted">{b.author}</p>
            <p className="price">${Number(b.price).toFixed(2)}</p>
            {hasRole('USER') ? (
              <button onClick={() => order(b)}>Order</button>
            ) : (
              <Link to="/login" className="muted">Login to order</Link>
            )}
          </div>
        ))}
      </div>
    </>
  )
}
