import { LogIn, Menu, Search, Ticket, UserRound, X } from 'lucide-react'
import { useState } from 'react'
import { Link, useLocation } from 'react-router'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { authApi } from '../../api/auth.api'
import { useAuthStore } from '../../store/useAuthStore'
import { useSeatSelectionStore } from '../../store/useSeatSelectionStore'
import { portal } from '../../utils/constants'
import { buttonClass } from '../atoms/Button'

export function Navbar() {
  const session = useAuthStore(state => state.session)
  const setSession = useAuthStore(state => state.setSession)
  const client = useQueryClient()
  const location = useLocation()
  const [open, setOpen] = useState(false)
  const [account, setAccount] = useState(false)
  async function logout() {
    if (!session) return
    setAccount(false)
    setSession(null)
    useSeatSelectionStore.getState().reset()
    client.clear()
    try { await authApi.logout(session.refreshToken) }
    catch { toast.error('Signed out here. The server could not revoke the session.') }
  }
  const category = new URLSearchParams(location.search).get('category')
  return <header className="site-header"><div className="site-container nav-inner">
    <Link to="/" className="brand" aria-label="aasana.lk home"><span className="brand-mark"><Ticket size={22} /></span><span>aasana<span className="brand-domain">.lk</span></span></Link>
    <nav className={`main-nav ${open ? 'nav-open' : ''}`} aria-label="Main navigation">
      {['Events', 'Concerts', 'Theatre', 'Sports'].map(item => <Link key={item}
        className={location.pathname === '/' && (item === 'Events' ? !category : category === item) ? 'active' : ''}
        to={item === 'Events' ? '/#events' : `/?category=${item}#events`} onClick={() => setOpen(false)}>{item}</Link>)}
    </nav>
    <div className="nav-actions">
      <Link to="/#event-search" aria-label="Find events" className="nav-search"><Search size={21} /></Link>
      {session ? <>
        <Link className="nav-portal" to={portal[session.user.role]}>{session.user.role === 'ROLE_ATTENDEE' ? 'My Tickets' : 'Portal'}</Link>
        <div className="account-menu">
          <button className="account-toggle" aria-expanded={account} aria-label="Account" onClick={() => setAccount(!account)}><UserRound size={19} /></button>
          {account && <div className="account-popover"><strong>{session.user.fullName}</strong><button onClick={() => void logout()}>Sign out</button></div>}
        </div>
      </> : <Link className={`${buttonClass('outline')} sign-in-link`} to="/login"><LogIn size={16} /> Sign In</Link>}
      <button className="mobile-nav-toggle" aria-label="Toggle navigation" aria-expanded={open} onClick={() => setOpen(!open)}>{open ? <X /> : <Menu />}</button>
    </div>
  </div></header>
}
