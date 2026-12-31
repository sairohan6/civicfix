import { CircleAlert, CircleCheck, X } from 'lucide-react'
import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { ToastContext, type ShowToast } from './toast'

interface Toast {
  id: number
  message: string
  kind: 'success' | 'error'
}

/** Shows one message at a time. A success leaves after 6 seconds; an error stays until closed. */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [toast, setToast] = useState<Toast | null>(null)
  const show = useCallback<ShowToast>((message, kind = 'success') => {
    setToast((previous) => ({ id: (previous?.id ?? 0) + 1, message, kind }))
  }, [])

  useEffect(() => {
    if (toast?.kind !== 'success') return
    const timer = setTimeout(() => setToast(null), 6000)
    return () => clearTimeout(timer)
  }, [toast])

  const Icon = toast?.kind === 'error' ? CircleAlert : CircleCheck
  return (
    <ToastContext value={show}>
      {children}
      {/* The live region stays in the page, because screen readers miss regions added with their text. */}
      <div role="status" className="pointer-events-none fixed inset-x-4 bottom-[calc(6.5rem+env(safe-area-inset-bottom))] z-20 flex justify-center lg:bottom-6">
        {toast && (
          <div key={toast.id} className="pointer-events-auto flex w-full motion-safe:animate-toast max-w-md items-center gap-3 rounded-xl border border-line bg-surface py-1.5 pr-1.5 pl-4 shadow-float">
            <Icon className={`size-5 shrink-0 ${toast.kind === 'error' ? 'text-danger' : 'text-verified'}`} aria-hidden="true" />
            <p className="flex-1 py-1.5">{toast.message}</p>
            <button type="button" aria-label="Close message" onClick={() => setToast(null)}
              className="grid size-12 shrink-0 place-items-center rounded-lg text-muted hover:bg-canvas">
              <X className="size-5" aria-hidden="true" />
            </button>
          </div>
        )}
      </div>
    </ToastContext>
  )
}
