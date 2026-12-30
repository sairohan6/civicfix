import { useState } from 'react'
import { toProblem } from '../../api/problem'
import type { Role } from '../../api/client'
import { useSession } from '../../auth/session'

const roleNames: Record<Role, string> = {
  CITIZEN: 'Citizen',
  WORKER: 'Worker',
  DEPT_ADMIN: 'Department admin',
  SUPER_ADMIN: 'Super admin',
}

export function HomePage() {
  const { user, signOut } = useSession()
  const [error, setError] = useState<string | null>(null)
  if (!user) return null

  return (
    <div className="mx-auto max-w-2xl px-4 py-4">
      <header className="flex items-center justify-between border-b border-slate-300 pb-3">
        <p className="font-semibold text-teal-800">CivicFix</p>
        <button type="button" className="px-2 py-1 font-medium text-teal-800 underline"
          onClick={() => signOut().catch((e: unknown) => setError(toProblem(e).message))}>
          Sign out
        </button>
      </header>
      <main className="py-8">
        {error && <p role="alert" className="mb-4 text-red-700">{error}</p>}
        <h1 className="text-2xl font-semibold break-words text-slate-900">Hello, {user.fullName}</h1>
        <p className="mt-2 break-words text-slate-700">
          Signed in as {user.email} ({roleNames[user.role]}).
        </p>
        <p className="mt-6 text-slate-700">Reporting a problem is not available yet. It arrives in milestone 2.</p>
      </main>
    </div>
  )
}
