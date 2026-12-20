import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { copyFileSync, mkdirSync } from 'fs';
import { resolve } from 'path';
import { homeDescription, homeTitle } from './src/shared/homeSearchContent.js';

export default defineConfig({
  plugins: [
    react(),
    {
      name: 'home-search-content',
      transformIndexHtml(html) {
        return html.replaceAll('%HOME_TITLE%', homeTitle).replaceAll('%HOME_DESCRIPTION%', homeDescription);
      }
    },
    {
      name: 'app-route-entries',
      writeBundle({ dir }) {
        // Keep direct entry points working even without a host-level SPA rewrite.
        for (const route of ['app', 'plus']) {
          const routeDir = resolve(dir, route);
          mkdirSync(routeDir, { recursive: true });
          copyFileSync(resolve(dir, 'index.html'), resolve(routeDir, 'index.html'));
        }
      }
    },
    {
      name: 'copy-sw',
      closeBundle() {
        try {
          copyFileSync(
            resolve('public/sw.js'),
            resolve('dist/sw.js')
          );
          console.log('✅ Service Worker copiado a dist/');
        } catch (err) {
          console.error('❌ Error copiando SW:', err);
        }
      }
    }
  ],
  resolve: {
    alias: {
      '@': resolve(__dirname, './src')
    }
  },
  build: {
    outDir: 'dist',
    assetsDir: 'assets',
    sourcemap: false
  }
});
