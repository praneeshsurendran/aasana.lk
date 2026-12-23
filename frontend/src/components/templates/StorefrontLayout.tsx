import { Outlet, useLocation } from 'react-router'
import { useEffect } from 'react'
import { Navbar } from '../organisms/Navbar'
import { Footer } from '../organisms/Footer'

export function StorefrontLayout() {
  const { pathname, hash } = useLocation()
  useEffect(() => {
    if (!hash) { window.scrollTo(0, 0); return }
    const id = hash.slice(1)
    const timer = window.setTimeout(() => {
      const target = document.getElementById(id)
      target?.scrollIntoView({ block: 'start' })
      if (id === 'event-search') target?.querySelector('input')?.focus({ preventScroll: true })
    }, 40)
    return () => window.clearTimeout(timer)
  }, [pathname, hash])

  return <><a className="skip-link" href="#main-content">Skip to content</a>
    <Navbar /><main id="main-content"><Outlet /></main><Footer /></>
}
