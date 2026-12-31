import type { PhotoSource } from '../../api/usePhoto'
import { ReportPhoto } from '../report/ReportPhoto'

interface Props {
  before: PhotoSource[]
  after: PhotoSource[]
  /** Said in the empty half. */
  noBefore?: string
  noAfter: string
}

/** The two photos people compare to judge a repair, side by side on every screen. */
export function BeforeAfter({ before, after, noBefore = 'No approved photo', noAfter }: Props) {
  return (
    <div className="grid grid-cols-2 gap-3">
      <Half title="Before" photos={before} empty={noBefore} />
      <Half title="After" photos={after} empty={noAfter} />
    </div>
  )
}

function Half({ title, photos, empty }: { title: 'Before' | 'After'; photos: PhotoSource[]; empty: string }) {
  const [first, ...more] = photos
  const label = (index: number) => `${title.toLowerCase()} photo ${index + 1}`
  return (
    <section aria-label={title}>
      <h3 className="mb-1.5 text-caption font-semibold text-muted">{title}</h3>
      {first ? (
        <ReportPhoto size="wide" {...first} label={label(0)} />
      ) : (
        <p className="grid aspect-4/3 place-items-center rounded-lg border border-dashed border-control p-3 text-center text-caption text-muted">
          {empty}
        </p>
      )}
      {more.length > 0 && (
        <div className="mt-2 flex flex-wrap gap-2">
          {more.map((photo, index) => <ReportPhoto key={photo.id} {...photo} label={label(index + 1)} />)}
        </div>
      )}
    </section>
  )
}
