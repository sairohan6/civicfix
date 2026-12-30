import { lazy, Suspense } from 'react'
import { Navigate, Route, Routes } from 'react-router'
import { MapLayout, RequireSession, RequireSignedOut } from './auth/guards'
import { CardListSkeleton } from './components/Skeleton'
import { AppLayout } from './components/AppLayout'
import { AccountPage } from './features/account/AccountPage'
import { LoginPage } from './features/auth/LoginPage'
import { RegisterPage } from './features/auth/RegisterPage'
import { HomePage } from './features/home/HomePage'

// The map library is large, so only the pages that use it load it.
const ReportPage = lazy(() => import('./features/report/ReportPage').then((m) => ({ default: m.ReportPage })))
const MapPage = lazy(() => import('./features/map/MapPage').then((m) => ({ default: m.MapPage })))

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<RequireSignedOut />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
      </Route>
      <Route element={<RequireSession />}>
        <Route element={<AppLayout />}>
          <Route path="/" element={<HomePage />} />
          <Route path="/report" element={
            <Suspense fallback={<div className="p-5"><CardListSkeleton label="Loading the form" /></div>}>
              <ReportPage />
            </Suspense>
          } />
          <Route path="/account" element={<AccountPage />} />
        </Route>
      </Route>
      <Route element={<MapLayout />}>
        <Route path="/map" element={
          <Suspense fallback={<div className="p-5"><CardListSkeleton label="Loading the map" /></div>}>
            <MapPage />
          </Suspense>
        } />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
