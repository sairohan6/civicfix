import { TriangleAlert } from 'lucide-react'
import { Link } from 'react-router'

/** People often report again instead of disputing. This only points it out; the admin decides. */
export function FailedFixHint({ mayBeFailedFixOf, newReportsNearby }: { mayBeFailedFixOf: number[]; newReportsNearby: number[] }) {
  const ids = [...mayBeFailedFixOf, ...newReportsNearby]
  if (ids.length === 0) return null
  return (
    <div className="mt-3 flex items-start gap-2 rounded-lg bg-danger-tint px-3 py-2">
      <TriangleAlert className="mt-0.5 size-5 shrink-0 text-danger" aria-hidden="true" />
      <p>
        {mayBeFailedFixOf.length > 0
          ? 'A repair may have failed. This came in at a place that was just marked as repaired: '
          : 'The repair may have failed. Since then, people reported at this place: '}
        {ids.map((id, index) => (
          <span key={id}>
            {index > 0 && ', '}
            <Link to={`/admin/issues/${id}`} className="inline-block py-2.5 font-semibold text-primary underline">issue #{id}</Link>
          </span>
        ))}
      </p>
    </div>
  )
}
