import { lazy, Suspense, type ComponentType, type ReactNode } from 'react'
import { Route, Routes } from 'react-router'
import { OpenLayout, RequireAdmin, RequireSession, RequireSignedOut, RequireSuperAdmin, RequireWorker, StartPage } from './auth/guards'
import { AppLayout } from './components/AppLayout'
import { Page } from './components/Page'
import { CardListSkeleton } from './components/Skeleton'
import { LoginPage } from './features/auth/LoginPage'
import { RegisterPage } from './features/auth/RegisterPage'
import { NotFoundPage } from './features/errors/ErrorPages'

/** Each area is a file of its own, so that a visitor's phone does not download the admin pages or the map. */
function later<K extends string>(load: () => Promise<Record<K, () => ReactNode>>, name: K, label: string) {
  const Loaded = lazy(async () => ({ default: (await load())[name] as ComponentType }))
  return <Suspense fallback={<Page><CardListSkeleton label={label} /></Page>}><Loaded /></Suspense>
}

const report = later(() => import('./features/report/ReportPage'), 'ReportPage', 'Loading the form')
const map = later(() => import('./features/map/MapPage'), 'MapPage', 'Loading the map')
const issue = later(() => import('./features/issue/IssuePage'), 'IssuePage', 'Loading the issue')
const tasks = later(() => import('./features/worker/TasksPage'), 'TasksPage', 'Loading your tasks')
const task = later(() => import('./features/worker/TaskPage'), 'TaskPage', 'Loading the task')
const notifications = later(() => import('./features/notifications/NotificationsPage'), 'NotificationsPage', 'Loading your notifications')
const account = later(() => import('./features/account/AccountPage'), 'AccountPage', 'Loading your account')
const queue = later(() => import('./features/admin/QueuePage'), 'QueuePage', 'Loading the queue')
const workspace = later(() => import('./features/admin/IssueWorkspace'), 'IssueWorkspacePage', 'Loading the issue')
const dashboard = later(() => import('./features/admin/DashboardPage'), 'DashboardPage', 'Loading the dashboard')
const staff = later(() => import('./features/admin/StaffPage'), 'StaffPage', 'Loading the people')
const setup = later(() => import('./features/admin/SetupPage'), 'SetupPage', 'Loading the setup')

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<RequireSignedOut />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
      </Route>
      <Route element={<RequireSession />}>
        <Route element={<AppLayout />}>
          <Route path="/report" element={report} />
          <Route path="/notifications" element={notifications} />
          <Route path="/account" element={account} />
          <Route element={<RequireWorker />}>
            <Route path="/tasks" element={tasks} />
            <Route path="/tasks/:id" element={task} />
          </Route>
          <Route element={<RequireAdmin />}>
            <Route path="/admin" element={queue} />
            <Route path="/admin/dashboard" element={dashboard} />
            <Route path="/admin/staff" element={staff} />
            <Route path="/admin/issues/:id" element={workspace} />
            <Route element={<RequireSuperAdmin />}>
              <Route path="/admin/setup" element={setup} />
            </Route>
          </Route>
        </Route>
      </Route>
      <Route element={<OpenLayout />}>
        <Route path="/" element={<StartPage />} />
        <Route path="/map" element={map} />
        <Route path="/issues/:id" element={issue} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}
