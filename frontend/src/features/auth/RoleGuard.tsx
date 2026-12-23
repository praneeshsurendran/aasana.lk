import { Navigate, Outlet, useLocation, Link } from 'react-router'
import type { Role } from '../../types/auth.types'
import { useAuthStore } from '../../store/useAuthStore'
import { buttonClass } from '../../components/atoms/Button'

export function RoleGuard({ allowedRoles }: { allowedRoles: readonly Role[] }) {
  const user = useAuthStore(state => state.session?.user)
  const location = useLocation()
  if (!user) return <Navigate to="/login" replace state={{ returnTo: location.pathname + location.search }} />
  if (!allowedRoles.includes(user.role)) return <div className="site-container page-section"><div className="panel empty-state">
    <h1>Access restricted</h1><p>This page requires a different account role.</p><Link to="/" className={buttonClass()}>Explore events</Link>
  </div></div>
  return <Outlet />
}
