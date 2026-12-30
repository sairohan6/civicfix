import { Card } from './Card'

/** Still, without shimmer: it holds the space so the page does not jump when content arrives. */
export function CardListSkeleton({ label, cards = 3 }: { label: string; cards?: number }) {
  return (
    <div role="status">
      <span className="sr-only">{label}</span>
      <div aria-hidden="true" className="space-y-3">
        {Array.from({ length: cards }, (_, i) => (
          <Card key={i}>
            <div className="h-5 w-2/5 rounded bg-line" />
            <div className="mt-3 h-4 w-4/5 rounded bg-canvas" />
            <div className="mt-2 h-4 w-1/4 rounded bg-canvas" />
          </Card>
        ))}
      </div>
    </div>
  )
}
