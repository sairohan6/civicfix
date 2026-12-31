import tailwindcss from '@tailwindcss/vite'
import basicSsl from '@vitejs/plugin-basic-ssl'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// The browser sees one origin, so the SameSite=Strict refresh cookie works and CORS is not needed.
// API_URL points a second copy of the frontend at another backend, for example the browser tests'.
const proxy = { '/api': process.env.API_URL ?? 'http://localhost:8081' }

export default defineConfig(({ mode }) => ({
  // "npm run phone" only. Phones allow GPS and Secure cookies over HTTPS, so the development server
  // gets a self-signed certificate instead of the application getting weaker settings.
  plugins: [react(), tailwindcss(), ...(mode === 'phone' ? [basicSsl({ name: 'civicfix-dev' })] : [])],
  server: { port: 5173, strictPort: true, proxy },
  preview: { port: 5174, strictPort: true, proxy },
  test: {
    include: ['src/**/*.test.{ts,tsx}'], // e2e/ belongs to Playwright
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
    testTimeout: 15_000,
    restoreMocks: true,
  },
}))
