import { useId, type InputHTMLAttributes, type SelectHTMLAttributes, type TextareaHTMLAttributes } from 'react'
import { controlStyles, describe, type FieldText } from './field'
import { FieldShell } from './FieldShell'

export function Input({ label, hint, error, ...input }: FieldText & InputHTMLAttributes<HTMLInputElement>) {
  const id = useId()
  const text = { label, hint, error }
  return (
    <FieldShell id={id} {...text}>
      <input {...describe(id, text)} className={controlStyles} {...input} />
    </FieldShell>
  )
}

export function TextArea({ label, hint, error, ...area }: FieldText & TextareaHTMLAttributes<HTMLTextAreaElement>) {
  const id = useId()
  const text = { label, hint, error }
  return (
    <FieldShell id={id} {...text}>
      <textarea {...describe(id, text)} rows={5} className={`${controlStyles} py-2.5`} {...area} />
    </FieldShell>
  )
}

export function Select({ label, hint, error, ...select }: FieldText & SelectHTMLAttributes<HTMLSelectElement>) {
  const id = useId()
  const text = { label, hint, error }
  return (
    <FieldShell id={id} {...text}>
      <select {...describe(id, text)} className={controlStyles} {...select} />
    </FieldShell>
  )
}
