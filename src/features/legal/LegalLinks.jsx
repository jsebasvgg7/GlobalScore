import { Link } from 'react-router-dom';
import { legalDocuments } from './legalContent';

export default function LegalLinks({ newTab = false }) {
  return <nav className="legal-links" aria-label="Documentos legales">
    {Object.entries(legalDocuments).map(([slug, document]) => (
      <Link key={slug} to={`/legal/${slug}`} target={newTab ? '_blank' : undefined} rel={newTab ? 'noopener noreferrer' : undefined}>{document.title}</Link>
    ))}
  </nav>;
}
