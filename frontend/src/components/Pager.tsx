import { Button } from './Button'

interface Props {
  page: number
  totalPages: number
  onPage: (page: number) => void
  labels?: [before: string, after: string]
}

/** Shown only when there is more than one page. */
export function Pager({ page, totalPages, onPage, labels = ['Previous', 'Next'] }: Props) {
  if (page === 0 && totalPages <= 1) return null
  return (
    <nav aria-label="Pages" className="mt-4 flex items-center justify-between gap-3">
      <Button variant="secondary" disabled={page === 0} onClick={() => onPage(page - 1)}>{labels[0]}</Button>
      <span className="text-caption text-muted">Page {page + 1} of {Math.max(1, totalPages)}</span>
      <Button variant="secondary" disabled={page + 1 >= totalPages} onClick={() => onPage(page + 1)}>{labels[1]}</Button>
    </nav>
  )
}
