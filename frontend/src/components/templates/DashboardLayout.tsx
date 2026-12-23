import { NavLink, Outlet } from 'react-router'

export function DashboardLayout({ label, links }: { label: string; links: { to: string; label: string }[] }) {
  return <div className="site-container dashboard">
    <aside><strong>{label}</strong><nav aria-label={label}>{links.map(link =>
      <NavLink key={link.to} end to={link.to}>{link.label}</NavLink>)}</nav></aside>
    <section className="dashboard-content"><Outlet /></section>
  </div>
}
