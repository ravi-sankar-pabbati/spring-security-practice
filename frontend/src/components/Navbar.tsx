import { NavLink, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'

export function Navbar() {
  const { session, hasRole, logout } = useAuth()
  const navigate = useNavigate()

  async function handleLogout() {
    await logout()
    navigate('/')
  }

  return (
    <nav className="navbar">
      <NavLink to="/" className="brand">📚 Bookstore</NavLink>
      <div className="links">
        <NavLink to="/" end>Books</NavLink>
        {hasRole('USER') && <NavLink to="/orders">My Orders</NavLink>}
        {hasRole('ADMIN') && (
          <>
            <NavLink to="/admin/books">Manage Books</NavLink>
            <NavLink to="/admin/orders">All Orders</NavLink>
          </>
        )}
        <NavLink to="/lab">Security Lab</NavLink>
      </div>
      <div className="session">
        {session ? (
          <>
            <span>
              {session.username}{' '}
              {session.roles.map((r) => (
                <span key={r} className={`badge badge-${r.toLowerCase()}`}>{r}</span>
              ))}
            </span>
            <button className="secondary" onClick={handleLogout}>Logout</button>
          </>
        ) : (
          <>
            <NavLink to="/login">Login</NavLink>
            <NavLink to="/register">Register</NavLink>
          </>
        )}
      </div>
    </nav>
  )
}
