import type { ReactNode } from 'react'

export function AuthLayout({ title, error, children }: { title: string; error?: string; children: ReactNode }) {
  return (
    <main className="mx-auto min-h-dvh w-full max-w-sm px-4 py-10">
      <p className="font-semibold text-teal-800">CivicFix</p>
      <h1 className="mt-6 text-2xl font-semibold text-slate-900">{title}</h1>
      {error && (
        <p role="alert" className="mt-4 rounded-md bg-red-50 px-3 py-2 text-sm text-red-800">
          {error}
        </p>
      )}
      {children}
    </main>
  )
}
