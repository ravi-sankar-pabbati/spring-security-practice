import { Link } from 'react-router-dom'

export function ForbiddenPage() {
  return (
    <div className="card narrow">
      <h1>403 · Forbidden</h1>
      <p>You're logged in, but your role doesn't allow this page.</p>
      <p className="muted">
        Try the <Link to="/lab">Security Lab</Link> to call the admin API directly and watch the backend refuse it too. Roles are managed in Keycloak, not here.
      </p>
    </div>
  )
}
