import type { ReactNode } from 'react'

const widths = { narrow: 'max-w-3xl', wide: 'max-w-6xl' }

/** The margins of every ordinary page. */
export function Page({ width = 'narrow', children }: { width?: keyof typeof widths; children: ReactNode }) {
  return <div className={`mx-auto ${widths[width]} px-5 py-6 lg:px-10 lg:py-10`}>{children}</div>
}
