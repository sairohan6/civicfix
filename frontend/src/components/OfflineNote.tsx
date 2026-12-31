import { WifiOff } from 'lucide-react'
import { useOnline } from './useOnline'

export function OfflineNote() {
  const online = useOnline()
  return (
    <div role="status">
      {!online && (
        <p className="flex items-center justify-center gap-2 bg-progress-tint px-5 py-2 text-caption font-semibold text-progress">
          <WifiOff className="size-4 shrink-0" aria-hidden="true" />
          You are offline. A report you have started stays on this device.
        </p>
      )}
    </div>
  )
}
