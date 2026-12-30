import { createContext, useContext } from 'react'

export type ShowToast = (message: string, kind?: 'success' | 'error') => void

export const ToastContext = createContext<ShowToast | null>(null)

export function useToast(): ShowToast {
  const show = useContext(ToastContext)
  if (!show) throw new Error('useToast needs a ToastProvider above it')
  return show
}
