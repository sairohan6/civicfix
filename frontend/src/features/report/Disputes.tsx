import type { Dispute } from '../../api/admin'
import { Card } from '../../components/Card'
import { formatDateTime } from '../../components/formatDate'
import { ReportPhoto } from './ReportPhoto'

/** Why earlier repairs were not accepted. For the team only. */
export function Disputes({ disputes }: { disputes: Dispute[] }) {
  if (disputes.length === 0) return null
  return (
    <Card>
      <h2 className="text-heading">Not accepted before</h2>
      <ul className="mt-3 divide-y divide-line">
        {disputes.map((dispute) => (
          <li key={dispute.round} className="py-4 first:pt-0 last:pb-0">
            <p className="break-words whitespace-pre-line">{dispute.comment ?? 'No comment was given.'}</p>
            <p className="mt-1 text-caption text-muted">Repair {dispute.round}, disputed {formatDateTime(dispute.createdAt)}</p>
            <div className="mt-2 flex flex-wrap gap-2">
              {dispute.photoIds.map((id, index) => (
                <ReportPhoto key={id} id={id} label={`photo ${index + 1} of the dispute about repair ${dispute.round}`} />
              ))}
            </div>
          </li>
        ))}
      </ul>
    </Card>
  )
}
