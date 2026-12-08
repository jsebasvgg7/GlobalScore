import { paths } from '@/shared/routing/paths';
import React from 'react';
import { Link } from 'react-router-dom';
import { Info, Percent } from 'lucide-react';
import { useProbabilityToggle } from '../hooks/useProbabilityPreference';
import './ProbabilityBar.css';

export default function ProbabilityBar({ currentUser }) {
  const { show, toggle, active, loaded, error } = useProbabilityToggle(currentUser);

  return (
    <div className="pb-bar">
      <div className="pb-text">
        <Info size={12} className="pb-icon" aria-hidden="true" />
        <span>
          {!loaded ? 'Verificando acceso Plus…' : error ? 'No se pudo verificar el acceso Plus. Se reintentará al volver a la ventana.' : !active
            ? <>Activa <Link className="pb-plus-link" to={paths.plus}>GlobalScore Plus</Link> para ver los pronósticos de los partidos.</>
            : show
            ? 'Los porcentajes son estadísticos: una guía, no una certeza. En el fútbol todo puede pasar.'
            : 'Pronósticos ocultos'}
        </span>
      </div>

      <div className="pb-control">
        <Percent size={12} className="pb-icon" aria-hidden="true" />
        <button
          type="button"
          role="switch"
          aria-checked={show}
          aria-label="Mostrar pronósticos"
          className={`pb-switch${show ? ' pb-switch--on' : ''}`}
          onClick={toggle}
          disabled={!active}
        >
          <span className="pb-knob" />
        </button>
      </div>
    </div>
  );
}
