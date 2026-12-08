import { useEffect, useRef, useState } from "react";
import { supabase } from "@/shared/services/supabase/client";

import "./TermsGate.css";

export { legalVersion as termsVersion } from '@/features/legal/legalContent';
import { legalVersion as termsVersion, legalDate } from '@/features/legal/legalContent';
import LegalLinks from '@/features/legal/LegalLinks';
import '@/features/legal/LegalPage.css';

export default function TermsGate() {
  const dialog = useRef(null);
  const [accepted, setAccepted] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    const element = dialog.current;
    element.showModal();
    return () => element.close();
  }, []);

  async function submit(action, message) {
    setBusy(true);
    setError("");
    try {
      const { error } = await action();
      if (error) setError(message);
    } catch {
      setError(message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <dialog ref={dialog} aria-labelledby="terms-title" onCancel={(event) => event.preventDefault()}
      className="terms-gate">
      <header className="terms-gate__header">
        <h1 id="terms-title">Términos y condiciones</h1>
        <p>Versión del {legalDate}</p>
      </header>
      <div className="terms-gate__document" tabIndex={0} role="region" aria-label="Texto de los términos y condiciones">
        <p>Consulta las condiciones de uso, el tratamiento de tus datos y las condiciones de Plus antes de aceptar. Los documentos se abren en una pestaña nueva.</p>
        <LegalLinks newTab />
      </div>
      <form className="terms-gate__footer" onSubmit={(event) => {
        event.preventDefault();
        if (accepted && !busy) {
          submit(() => supabase.auth.updateUser({ data: { terms_version: termsVersion } }),
            "No se pudo guardar la aceptación. Inténtalo de nuevo.");
        }
      }}>
        <label className="terms-gate__check">
          <input type="checkbox" required checked={accepted} disabled={busy} onChange={(event) => setAccepted(event.target.checked)} />
          Acepto los términos y condiciones
        </label>
        {error && <p role="alert" className="terms-gate__error">{error}</p>}
        <div className="terms-gate__actions">
          <button type="button" disabled={busy} onClick={() =>
            submit(() => supabase.auth.signOut(), "No se pudo cerrar la sesión.")}>
            Cerrar sesión
          </button>
          <button type="submit" disabled={!accepted || busy}
            className="terms-gate__primary">
            Confirmar
          </button>
        </div>
      </form>
    </dialog>
  );
}
