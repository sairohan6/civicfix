export type ButtonVariant = 'primary' | 'secondary' | 'quiet' | 'danger' | 'inverted'

const base =
  'inline-flex min-h-12 items-center justify-center gap-2 rounded-lg px-5 text-center text-body font-semibold disabled:opacity-60'

const variants: Record<ButtonVariant, string> = {
  primary: 'bg-primary text-on-primary hover:bg-primary-strong',
  secondary: 'border border-control bg-surface text-primary hover:bg-primary-tint',
  /** For something small beside a stronger button. */
  quiet: 'text-primary hover:bg-primary-tint',
  /** For a step that takes something away from someone. */
  danger: 'border border-danger bg-surface text-danger hover:bg-danger-tint',
  /** For the main action on a blue panel. The same in both themes, like the panel. */
  inverted: 'bg-on-deep text-deep hover:bg-on-deep-muted',
}

export function buttonStyles(variant: ButtonVariant, extra = '') {
  return `${base} ${variants[variant]} ${extra}`
}
