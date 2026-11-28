import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// The server serves the build from /static/panel/ and maps /admin to its index.html.
// Maven sets TINKERBLINK_UI_OUT_DIR (http-admin/target/classes/static/panel); a manual "npm run build" writes dist/.
// "npm run dev" proxies the API to a local server: TINKERBLINK_SERVER=https://127.0.0.1:9443 by default.
export default defineConfig({
  base: '/static/panel/',
  plugins: [react()],
  build: {
    outDir: process.env.TINKERBLINK_UI_OUT_DIR ?? 'dist',
    emptyOutDir: true,
    // no inline scripts or styles: the admin pages have a strict Content-Security-Policy
    assetsInlineLimit: 0,
  },
  server: {
    proxy: {
      '/admin': {
        target: process.env.TINKERBLINK_SERVER ?? 'https://127.0.0.1:9443',
        secure: false,
        changeOrigin: true,
      },
    },
  },
});
