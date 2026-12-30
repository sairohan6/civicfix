export interface FieldText {
  label: string
  hint?: string
  error?: string
}

export const controlStyles =
  'mt-1.5 min-h-12 w-full rounded-lg border border-control bg-surface px-3 text-body aria-invalid:border-2 aria-invalid:border-danger'

/** The attributes that connect a control to its label, hint and error. */
export function describe(id: string, { hint, error }: FieldText) {
  return {
    id,
    'aria-invalid': error ? true : undefined,
    'aria-describedby': [error && `${id}-error`, hint && `${id}-hint`].filter(Boolean).join(' ') || undefined,
  }
}
