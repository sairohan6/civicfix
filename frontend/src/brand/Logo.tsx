/** A map pin with a tick: the place, and the confirmation. */
export function Logo({ inverted = false }: { inverted?: boolean }) {
  return (
    <span className={`inline-flex items-center gap-2 font-sign text-heading ${inverted ? 'text-on-deep' : 'text-primary'}`}>
      <svg viewBox="0 0 32 32" className="size-8" aria-hidden="true">
        <path fill="currentColor" d="M16 1C9.4 1 4 6.3 4 12.8 4 21.5 16 31 16 31s12-9.5 12-18.2C28 6.3 22.6 1 16 1Z" />
        <path d="m10.5 13 4 4 7.5-8" fill="none" strokeWidth="3.2" strokeLinecap="round" strokeLinejoin="round"
          className={inverted ? 'stroke-deep' : 'stroke-on-primary'} />
      </svg>
      CivicFix
    </span>
  )
}
