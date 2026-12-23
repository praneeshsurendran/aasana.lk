import { Link } from 'react-router'
import { Ticket } from 'lucide-react'

export function Footer() {
  return <footer className="site-footer"><div className="site-container footer-inner">
    <Link to="/" className="brand" aria-label="aasana.lk home"><span className="brand-mark"><Ticket size={19} /></span><span>aasana<span className="brand-domain">.lk</span></span></Link>
    <nav aria-label="Footer"><Link to="/#events">Explore events</Link><Link to="/my-tickets">My tickets</Link></nav>
    <span>© {new Date().getFullYear()} aasana.lk</span>
  </div></footer>
}
