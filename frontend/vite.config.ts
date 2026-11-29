import { fileURLToPath, URL } from 'node:url';
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
    // Ziel des Backends im Dev-Modus; mit API_ZIEL umstellbar, wenn Port 8080 belegt ist.
    proxy: { '/api': process.env.API_ZIEL ?? 'http://localhost:8080' },
  },
});
