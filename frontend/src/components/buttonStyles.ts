export type ButtonVariant = 'primary' | 'secondary' | 'inverted'

const base =
  'inline-flex min-h-12 items-center justify-center gap-2 rounded-lg px-5 text-body font-semibold disabled:opacity-60'

const variants: Record<ButtonVariant, string> = {
  primary: 'bg-primary text-on-primary hover:bg-primary-strong',
  secondary: 'border border-control bg-surface text-primary hover:bg-primary-tint',
  /** For the main action on a primary-coloured background. */
  inverted: 'bg-surface text-primary hover:bg-primary-tint',
}

export function buttonStyles(variant: ButtonVariant, extra = '') {
  return `${base} ${variants[variant]} ${extra}`
}
