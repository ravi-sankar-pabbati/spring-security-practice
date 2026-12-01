import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    // 5173 = first bookstore example. strictPort: fail instead of silently picking another
    // port, because Keycloak only accepts redirects back to http://localhost:5174/*
    port: 5174,
    strictPort: true,
    // The browser calls /api on :5174, Vite forwards it to Spring Boot on :8081.
    // Keycloak (:8180) is NOT proxied: the login page must be on Keycloak's own origin.
    proxy: {
      '/api': 'http://localhost:8081',
    },
  },
})
