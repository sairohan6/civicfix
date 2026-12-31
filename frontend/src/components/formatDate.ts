const locale = 'en-IN'

export function formatDate(iso: string) {
  return new Date(iso).toLocaleDateString(locale, { day: 'numeric', month: 'long', year: 'numeric' })
}

export function formatDateTime(iso: string) {
  return new Date(iso).toLocaleString(locale, { day: 'numeric', month: 'long', year: 'numeric', hour: 'numeric', minute: '2-digit' })
}

const relative = new Intl.RelativeTimeFormat(locale, { numeric: 'auto' })

/** "in 5 hours", "3 days ago". */
export function fromNow(iso: string, now = Date.now()) {
  const minutes = (new Date(iso).getTime() - now) / 60_000
  if (Math.abs(minutes) < 60) return relative.format(Math.round(minutes), 'minute')
  if (Math.abs(minutes) < 48 * 60) return relative.format(Math.round(minutes / 60), 'hour')
  return relative.format(Math.round(minutes / 60 / 24), 'day')
}

export const formatNumber = (value: number) => value.toLocaleString(locale)

export const count = (value: number, one: string, many: string) => `${formatNumber(value)} ${value === 1 ? one : many}`
