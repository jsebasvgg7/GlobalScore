import { useEffect } from 'react';
import { Link, useParams } from 'react-router-dom';
import { legalDate, legalDocuments } from './legalContent';
import LegalLinks from './LegalLinks';
import './LegalPage.css';

export default function LegalPage() {
  const { document: slug } = useParams();
  const document = Object.hasOwn(legalDocuments, slug) ? legalDocuments[slug] : null;
  useEffect(() => {
    const previousTitle = window.document.title;
    window.document.title = `${document?.title || 'Información legal'} · GlobalScore`;
    window.scrollTo(0, 0);
    return () => { window.document.title = previousTitle; };
  }, [document]);
  return <main className="legal-page" id="legal-main">
    <header className="legal-page-header">
      <Link className="legal-brand" to="/">GLOBALSCORE <span>/ LEGAL</span></Link>
      <a href="mailto:globalscore.oficial@gmail.com">Contacto</a>
    </header>
    <LegalLinks />
    {document ? <>
      <div className="legal-intro"><p className="legal-eyebrow">INFORMACIÓN DEL SERVICIO</p><h1>{document.title}</h1><p>{document.description}</p><small>Versión del {legalDate}</small></div>
      <div className="legal-layout">
        <aside><nav aria-label="Contenido del documento"><p>EN ESTA PÁGINA</p>{document.sections.map(([title], index) => <a key={title} href={`#seccion-${index + 1}`}>{String(index + 1).padStart(2, '0')} · {title}</a>)}</nav></aside>
        <article aria-label={document.title}>
          {document.sections.map(([title, text], index) => <section id={`seccion-${index + 1}`} key={title}><span className="legal-section-number">{String(index + 1).padStart(2, '0')}</span><h2>{title}</h2><p>{text}</p></section>)}
          <section className="legal-contact"><h2>¿Necesitas ayuda?</h2><p>Consultas, solicitudes sobre tus datos y reclamaciones:</p><a href="mailto:globalscore.oficial@gmail.com">globalscore.oficial@gmail.com</a><p><a href="https://www.sic.gov.co" target="_blank" rel="noopener noreferrer">Superintendencia de Industria y Comercio ↗</a></p></section>
        </article>
      </div>
    </> : <div className="legal-intro"><h1>Documento no encontrado</h1><p>Selecciona uno de los documentos legales del menú.</p></div>}
  </main>;
}
