import { CircleAlert } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router'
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
    <div className="min-h-dvh bg-surface lg:grid lg:grid-cols-[minmax(0,1.1fr)_minmax(0,1fr)]">
      <div className="relative overflow-hidden bg-deep text-on-deep lg:flex lg:min-h-dvh lg:flex-col">
        <div className="relative z-1 flex items-center justify-between gap-4 p-5 lg:block lg:p-12">
          <Link to="/" aria-label="CivicFix, start page" className="inline-block rounded-lg"><Logo inverted /></Link>
          <p className="hidden max-w-lg text-display text-balance lg:mt-14 lg:block lg:font-sign">It’s fixed when you say it’s fixed.</p>
        </div>
        <StreetPicture className="absolute inset-x-0 bottom-0 hidden h-1/2 w-full lg:block" />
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
