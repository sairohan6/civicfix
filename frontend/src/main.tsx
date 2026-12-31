import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router'
import { SessionProvider } from './auth/SessionProvider'
import { ErrorBoundary } from './features/errors/ErrorBoundary'
import { ToastProvider } from './components/ToastProvider'
import './index.css'
import { AppRoutes } from './routes'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <SessionProvider>
        <ToastProvider>
          <ErrorBoundary><AppRoutes /></ErrorBoundary>
        </ToastProvider>
      </SessionProvider>
    </BrowserRouter>
  </StrictMode>,
)
