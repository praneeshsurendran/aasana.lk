import { lazy, Suspense, type ReactNode } from 'react'
import { createBrowserRouter, Link, useRouteError } from 'react-router'
import { Spinner } from '../components/atoms/Spinner'
import { StorefrontLayout } from '../components/templates/StorefrontLayout'
import { DashboardLayout } from '../components/templates/DashboardLayout'
import { RoleGuard } from '../features/auth/RoleGuard'

const Home = lazy(() => import('../features/attendee/HomePage'))
const Details = lazy(() => import('../features/attendee/EventDetailsPage'))
const Seats = lazy(() => import('../features/attendee/SeatSelectionPage'))
const Checkout = lazy(() => import('../features/attendee/CheckoutPage'))
const MyBookings = lazy(() => import('../features/attendee/MyBookingsPage'))
const Tickets = lazy(() => import('../features/attendee/MyTicketsPage'))
const Login = lazy(() => import('../features/auth/LoginPage'))
const Register = lazy(() => import('../features/auth/RegisterPage'))
const Organizer = lazy(() => import('../features/organizer/OrganizerDashboardPage'))
const EventSales = lazy(() => import('../features/organizer/EventSalesPage'))
const Gate = lazy(() => import('../features/venue-staff/GateCheckInPage'))
const Audit = lazy(() => import('../features/admin/AuditTrailPage'))
const UserManagement = lazy(() => import('../features/admin/UserManagementPage'))
const Health = lazy(() => import('../features/admin/SystemHealthPage'))

const screen = (node: ReactNode) => <Suspense fallback={<Spinner />}>{node}</Suspense>
function RouteError() {
  const problem = useRouteError()
  return <main className="site-container page-section"><h1>Unable to open this page</h1>
    <p role="alert">{problem instanceof Error ? problem.message : 'An unexpected error occurred.'}</p><Link to="/">Back to events</Link>
  </main>
}

export const router = createBrowserRouter([{
  element: <StorefrontLayout />, errorElement: <RouteError />, children: [
    { index: true, element: screen(<Home />) },
    { path: 'events/:id', element: screen(<Details />) },
    { path: 'events/:id/seats', element: screen(<Seats />) },
    { path: 'login', element: screen(<Login />) },
    { path: 'register', element: screen(<Register />) },
    { element: <RoleGuard allowedRoles={['ROLE_ATTENDEE']} />, children: [
      { path: 'events/:id/checkout/:bookingId?', element: screen(<Checkout />) },
      { path: 'my-tickets', element: screen(<Tickets />) },
      { path: 'my-bookings', element: screen(<MyBookings />) },
    ] },
    { element: <RoleGuard allowedRoles={['ROLE_ORGANIZER']} />, children: [{
      path: 'organizer', element: <DashboardLayout label="Organizer portal" links={[{ to: '/organizer', label: 'My events' }]} />,
      children: [{ index: true, element: screen(<Organizer />) },
        { path: 'events/:id/sales', element: screen(<EventSales />) }],
    }] },
    { element: <RoleGuard allowedRoles={['ROLE_VENUE_STAFF']} />, children: [{
      path: 'gate', element: <DashboardLayout label="Venue staff portal" links={[{ to: '/gate', label: 'Gate check-in' }]} />,
      children: [{ index: true, element: screen(<Gate />) }],
    }] },
    { element: <RoleGuard allowedRoles={['ROLE_ADMIN']} />, children: [{
      path: 'admin', element: <DashboardLayout label="Admin portal" links={[
        { to: '/admin', label: 'Audit trail' }, { to: '/admin/users', label: 'Users' }, { to: '/admin/health', label: 'System health' },
      ]} />, children: [
        { index: true, element: screen(<Audit />) },
        { path: 'users', element: screen(<UserManagement />) },
        { path: 'health', element: screen(<Health />) },
      ],
    }] },
    { path: '*', element: <div className="site-container page-section">
      <h1>Page not found</h1><Link className="text-link" to="/">Back to events</Link>
    </div> },
  ],
}])
