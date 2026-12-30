import { CircleAlert } from 'lucide-react'
import type { ReactNode } from 'react'
import { describe, type FieldText } from './field'

export function FieldShell({ id, label, hint, error, children }: FieldText & { id: string; children: ReactNode }) {
  return (
    <div>
      <label htmlFor={id} className="block font-semibold">{label}</label>
      {hint && <p id={`${id}-hint`} className="text-caption text-muted">{hint}</p>}
      {children}
      {error && <FieldError id={`${id}-error`}>{error}</FieldError>}
    </div>
  )
}

/** For a question answered with several controls, such as photos. */
export function FieldGroup({ id, label, hint, error, children }: FieldText & { id: string; children: ReactNode }) {
  return (
    <fieldset tabIndex={-1} data-invalid={error ? true : undefined} className="min-w-0 rounded-lg"
      aria-describedby={describe(id, { label, hint, error })['aria-describedby']}>
      <legend className="font-semibold">{label}</legend>
      {hint && <p id={`${id}-hint`} className="text-caption text-muted">{hint}</p>}
      {children}
      {error && <FieldError id={`${id}-error`}>{error}</FieldError>}
    </fieldset>
  )
}

function FieldError({ id, children }: { id: string; children: string }) {
  return (
    <p id={id} className="mt-1.5 flex items-start gap-1.5 text-caption font-semibold text-danger">
      <CircleAlert className="mt-px size-4 shrink-0" aria-hidden="true" />
      {children}
    </p>
  )
}
