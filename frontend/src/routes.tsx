import { lazy, Suspense } from 'react'
import { Navigate, Route, Routes } from 'react-router'
import { MapLayout, RequireAdmin, RequireSession, RequireSignedOut, RequireWorker } from './auth/guards'
import { CardListSkeleton } from './components/Skeleton'
import { AppLayout } from './components/AppLayout'
import { AccountPage } from './features/account/AccountPage'
import { DashboardPage } from './features/admin/DashboardPage'
import { QueuePage } from './features/admin/QueuePage'
import { StaffPage } from './features/admin/StaffPage'
import { LoginPage } from './features/auth/LoginPage'
import { RegisterPage } from './features/auth/RegisterPage'
import { NotificationsPage } from './features/notifications/NotificationsPage'
import { TasksPage } from './features/worker/TasksPage'
import { HomePage } from './features/home/HomePage'

// The map library is large, so only the pages that use it load it.
const ReportPage = lazy(() => import('./features/report/ReportPage').then((m) => ({ default: m.ReportPage })))
const MapPage = lazy(() => import('./features/map/MapPage').then((m) => ({ default: m.MapPage })))
const TaskPage = lazy(() => import('./features/worker/TaskPage').then((m) => ({ default: m.TaskPage })))
const IssuePage = lazy(() => import('./features/admin/IssuePage').then((m) => ({ default: m.IssuePage })))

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
          <Route path="/notifications" element={<NotificationsPage />} />
          <Route path="/account" element={<AccountPage />} />
          <Route element={<RequireWorker />}>
            <Route path="/tasks" element={<TasksPage />} />
            <Route path="/tasks/:id" element={
              <Suspense fallback={<div className="p-5"><CardListSkeleton label="Loading the task" /></div>}>
                <TaskPage />
              </Suspense>
            } />
          </Route>
          <Route element={<RequireAdmin />}>
            <Route path="/admin" element={<QueuePage />} />
            <Route path="/admin/dashboard" element={<DashboardPage />} />
            <Route path="/admin/staff" element={<StaffPage />} />
            <Route path="/admin/issues/:id" element={
              <Suspense fallback={<div className="p-5"><CardListSkeleton label="Loading the issue" /></div>}>
                <IssuePage />
              </Suspense>
            } />
          </Route>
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
