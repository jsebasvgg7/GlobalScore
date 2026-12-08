import { Link } from 'react-router-dom';
import { paths } from '../routing/paths';

export default function NotFoundPage() {
  return (
    <main className="plus-page">
      <div className="plus-page-inner" role="status">
        <p>404</p>
        <h1>Página no encontrada</h1>
        <p>La página que buscas no está disponible.</p>
        <Link to={paths.dashboard}>Volver al inicio</Link>
      </div>
    </main>
  );
}
