import { useEffect, useId, useRef } from 'react';
import { ArrowRight, ChartNoAxesCombined, Clock3, Palette, X } from 'lucide-react';
import '../styles/PlusActivationModal.css';
import PlusTicketArtwork from './PlusTicketArtwork';

const benefits = [
  { icon: ChartNoAxesCombined, label: 'Pronósticos de los partidos' },
  { icon: Palette, label: 'Personaliza tu perfil' },
  { icon: Clock3, label: 'Edita hasta el inicio del partido' },
];

export default function PlusActivationModal({ open, onDismiss, onExplore, theme }) {
  const dialog = useRef(null);
  const heading = useRef(null);
  const titleId = useId();
  const descriptionId = useId();

  useEffect(() => {
    const element = dialog.current;
    if (open && !element.open) {
      element.showModal();
      heading.current?.focus({ preventScroll: true });
    }
    if (!open && element.open) element.close();
    if (!open) return;
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      document.body.style.overflow = previousOverflow;
      element.close();
    };
  }, [open]);

  const keepFocusInside = (event) => {
    if (event.key !== 'Tab') return;
    const buttons = [...event.currentTarget.querySelectorAll('button:not([disabled])')];
    const first = buttons[0];
    const last = buttons.at(-1);
    if (event.shiftKey && (document.activeElement === first || document.activeElement === heading.current)) {
      event.preventDefault();
      last?.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first?.focus();
    }
  };

  const dismissBackdrop = (event) => {
    if (event.target !== event.currentTarget) return;
    const bounds = event.currentTarget.getBoundingClientRect();
    if (event.clientX < bounds.left || event.clientX > bounds.right || event.clientY < bounds.top || event.clientY > bounds.bottom) onDismiss();
  };

  return (
    <dialog
      ref={dialog}
      className="plus-activation"
      data-theme={theme}
      aria-labelledby={titleId}
      aria-describedby={descriptionId}
      onCancel={(event) => { event.preventDefault(); onDismiss(); }}
      onClick={dismissBackdrop}
      onKeyDown={keepFocusInside}
    >
      <span className="plus-activation-handle" aria-hidden="true" />
      <button className="plus-activation-close" type="button" onClick={onDismiss} aria-label="Cerrar bienvenida Plus">
        <X size={19} strokeWidth={1.7} />
      </button>
      <div className="plus-activation-heading">
        <p className="plus-activation-eyebrow">BIENVENIDO A GLOBALSCORE PLUS</p>
        <h1 ref={heading} id={titleId} tabIndex={-1}>Tu Plus ya está activo<span aria-hidden="true">.</span></h1>
        <p id={descriptionId}>Una nueva forma de vivir GlobalScore.</p>
      </div>
      <div className="plus-activation-art" aria-hidden="true">
        <span className="plus-activation-confetti"><i /><i /><i /><i /><i /><i /></span>
        <PlusTicketArtwork />
      </div>
      <ul className="plus-activation-benefits">
        {benefits.map(({ icon: Icon, label }) => (
          <li key={label}><span><Icon size={18} strokeWidth={1.7} /></span>{label}</li>
        ))}
      </ul>
      <p className="plus-activation-validity">Consulta la vigencia en tu cuenta</p>
      <button className="plus-activation-primary" type="button" onClick={onExplore}>
        Explorar mi Plus <ArrowRight size={17} />
      </button>
      <button className="plus-activation-secondary" type="button" onClick={onDismiss}>Volver al inicio</button>
    </dialog>
  );
}
