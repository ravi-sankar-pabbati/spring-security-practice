import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // The browser calls /api on :5173, Vite forwards it to Spring Boot on :8080.
    // To the browser it's all one origin -> no CORS, and the refresh cookie just works.
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
