import { CircleAlert } from 'lucide-react'
import type { ReactNode } from 'react'
import { Logo } from '../../brand/Logo'
import { StreetPicture } from '../../brand/StreetPicture'
import { PageHeader } from '../../components/PageHeader'

interface Props {
  title: string
  error?: string
  children: ReactNode
}

export function AuthLayout({ title, error, children }: Props) {
  return (
    <div className="min-h-dvh bg-surface lg:grid lg:grid-cols-2">
      <div className="relative overflow-hidden bg-primary text-on-primary lg:flex lg:min-h-dvh lg:flex-col">
        <div className="relative z-1 max-w-xl p-5 pb-40 lg:p-12">
          <Logo inverted />
          <p className="mt-5 text-heading lg:mt-16 lg:text-title">It’s fixed when you say it’s fixed.</p>
          <p className="mt-2 hidden max-w-md text-on-primary-muted lg:block">
            Report a pothole, a broken light or a leak. When the team says it is done, the people who
            reported it can confirm or dispute the fix.
          </p>
        </div>
        <StreetPicture className="absolute inset-x-0 bottom-0 h-40 w-full lg:h-3/5" />
      </div>
      <main className="mx-auto w-full max-w-md px-5 py-8 lg:self-center lg:py-12">
        <PageHeader title={title} />
        {error && (
          <p role="alert" className="mt-5 flex items-start gap-2 rounded-lg bg-danger-tint px-4 py-3 font-semibold text-danger">
            <CircleAlert className="mt-0.5 size-5 shrink-0" aria-hidden="true" />
            {error}
          </p>
        )}
        {children}
      </main>
    </div>
  )
}
