/// <reference types="vitest/config" />
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// In development the Spring Boot app runs on :8080; Vite forwards API calls and photos to it, so the browser
// sees one origin, as in production (where Spring serves this app's build).
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
      '/images': 'http://localhost:8080',
    },
  },
  build: {
    // No inline scripts or styles, so the Content-Security-Policy can stay 'self' only.
    assetsInlineLimit: 0,
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test-setup.ts'],
  },
})
