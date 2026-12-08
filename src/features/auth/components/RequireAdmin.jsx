import { PageLoader } from '@/shared/ui/GlobalLoader';
import NotFoundPage from '@/shared/pages/NotFoundPage';

export default function RequireAdmin({ access, children }) {
  if (access.loading) return <PageLoader />;
  return access.allowed ? children : <NotFoundPage />;
}
