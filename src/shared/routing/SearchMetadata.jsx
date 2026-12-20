import { useEffect } from 'react';
import { useLocation } from 'react-router-dom';
import { legalDocuments } from '../../features/legal/legalContent';
import { homeDescription, homeTitle } from '../homeSearchContent';

export default function SearchMetadata() {
  const { pathname } = useLocation();

  useEffect(() => {
    const path = pathname.replace(/\/+$/, '') || '/';
    const slug = path.match(/^\/legal\/([^/]+)$/)?.[1];
    const legal = slug && Object.hasOwn(legalDocuments, slug) ? legalDocuments[slug] : null;
    const indexable = path === '/' || Boolean(legal);

    document.title = legal ? `${legal.title} · GlobalScore` : indexable ? homeTitle : 'GlobalScore';
    const description = document.head.querySelector('meta[name="description"]');
    description.content = legal?.description ?? homeDescription;

    if (indexable) {
      const canonical = document.createElement('link');
      canonical.rel = 'canonical';
      canonical.href = new URL(path, 'https://globalscore.me').href;
      document.head.append(canonical);
      return () => canonical.remove();
    }

    const robots = document.createElement('meta');
    robots.name = 'robots';
    robots.content = 'noindex';
    document.head.append(robots);
    return () => robots.remove();
  }, [pathname]);

  return null;
}
