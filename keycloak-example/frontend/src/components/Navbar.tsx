import { NavLink } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { KEYCLOAK_URL } from '../auth/oidc'

export function Navbar() {
  const { session, hasRole, login, register, logout } = useAuth()

  return (
    <nav className="navbar">
      <NavLink to="/" className="brand">📚 Bookstore <span className="badge badge-kc">Keycloak</span></NavLink>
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
            {/* Keycloak's own page where users change their password, see sessions, etc. */}
            <a href={`${KEYCLOAK_URL}/realms/bookstore/account`} target="_blank" rel="noreferrer">Account</a>
            <button className="secondary" onClick={() => logout()}>Logout</button>
          </>
        ) : (
          <>
            <button onClick={() => login(window.location.pathname)}>Login</button>
            <button className="secondary" onClick={() => register()}>Register</button>
          </>
        )}
      </div>
    </nav>
  )
}
