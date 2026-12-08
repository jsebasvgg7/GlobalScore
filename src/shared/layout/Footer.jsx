import LegalLinks from '@/features/legal/LegalLinks';
import '@/features/legal/LegalPage.css';
import './Footer.css';

export default function Footer({ showLinks = true }) {
  return <footer className="app-footer">
    {showLinks && <LegalLinks />}
    <span className="footer-text">© {new Date().getFullYear()} Hermanos Vega · GlobalScore</span>
  </footer>;
}
