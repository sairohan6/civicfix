import { Camera, CircleCheckBig, EyeOff, Hammer, MapPinned, Plus, RotateCcw, Scale, ShieldCheck, Users, type LucideIcon } from 'lucide-react'
import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { getPublicTotals, type PublicTotals } from '../../api/analytics'
import { useLoaded } from '../../api/useLoaded'
import { ButtonLink } from '../../components/Button'
import { formatNumber } from '../../components/formatDate'
import { StatusBadge } from '../../components/StatusBadge'

// The map library is large. It loads when its place comes into view and the page has nothing else to do.
const MapPreview = lazy(() => import('../map/MapPreview').then((m) => ({ default: m.MapPreview })))

export function LandingPage() {
  const { data: totals, failure } = useLoaded(getPublicTotals)
  return (
    <>
      <title>CivicFix: it’s fixed when you say it’s fixed</title>
      <section className="bg-deep text-on-deep">
        <div className="mx-auto grid max-w-6xl gap-8 px-5 py-10 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.05fr)] lg:items-center lg:gap-12 lg:px-10 lg:py-16">
          <div>
            <h1 className="text-display text-balance">It’s fixed when you say it’s fixed.</h1>
            <p className="mt-5 max-w-prose text-on-deep-muted">
              Report a pothole, a broken light or a leak. The team must show a photo of the repair, and the people who
              reported the problem decide whether it really is gone.
            </p>
            <div className="mt-7 flex flex-wrap gap-3">
              <ButtonLink to="/report" variant="inverted"><Plus className="size-5" aria-hidden="true" />Report a problem</ButtonLink>
              <Link to="/map" className="inline-flex min-h-12 items-center rounded-lg border border-on-deep-muted px-5 font-semibold hover:bg-deep-line">
                Explore the map
              </Link>
            </div>
          </div>
          <Preview />
        </div>
      </section>

      <section aria-labelledby="now" className="border-b border-line bg-surface">
        <div className="mx-auto max-w-6xl px-5 py-8 lg:px-10">
          <h2 id="now" className="text-heading">In this CivicFix right now</h2>
          {failure ? <p className="mt-2 text-muted">The numbers did not load. Reload the page to try again.</p> : <Totals totals={totals} />}
        </div>
      </section>

      <section aria-labelledby="how" className="mx-auto max-w-6xl px-5 py-12 lg:px-10 lg:py-16">
        <h2 id="how" className="text-title">How a repair gets verified</h2>
        <ol className="mt-8 grid gap-x-6 lg:grid-cols-4">
          <Step icon={Camera} title="You report it">A photo, a place on the map and a few words. If someone has reported it already, you join them.</Step>
          <Step icon={Hammer} title="The team repairs it">You see when it is reviewed, assigned and started. Finishing needs a photo.</Step>
          <Step icon={Users} title="The reporters check">Everyone who reported it compares before and after, and has 7 days to answer.</Step>
          <Step icon={Scale} title="The answers decide" last>Not the team, and not a deadline that passes quietly.</Step>
        </ol>
        <h3 className="mt-10 font-sign text-heading">There are three ways it can end</h3>
        <ul className="mt-4 divide-y divide-line border-y border-line">
          <Ending icon={CircleCheckBig} title="More than half confirm it" badge={<StatusBadge status="CLOSED" closureReason="CITIZEN_VERIFIED" />}>
            Only this counts as a success.
          </Ending>
          <Ending icon={RotateCcw} title="One person disputes it with a photo" badge={<StatusBadge status="UNDER_REVIEW" closureReason={null} />}>
            The issue opens again at once, with a new deadline.
          </Ending>
          <Ending icon={EyeOff} title="Too few people answer" badge={<StatusBadge status="CLOSED" closureReason="UNVERIFIED" />}>
            It closes, but it is counted apart and never as a success.
          </Ending>
        </ul>
      </section>

      <section aria-labelledby="private" className="border-t border-line bg-surface">
        <div className="mx-auto grid max-w-6xl gap-6 px-5 py-12 lg:grid-cols-[18rem_minmax(0,1fr)] lg:px-10">
          <h2 id="private" className="text-title">What others can see</h2>
          <dl className="grid gap-6 sm:grid-cols-3">
            <Fact icon={EyeOff} title="Never your name">Names and your own words are not on the map or on public pages.</Fact>
            <Fact icon={ShieldCheck} title="Checked photos only">A photo stays private until an admin has approved it.</Fact>
            <Fact icon={MapPinned} title="An approximate place">Public pins are rounded to about 11 metres.</Fact>
          </dl>
        </div>
      </section>

      <footer className="border-t border-line py-8 text-caption text-muted">
        <p className="mx-auto max-w-6xl px-5 lg:px-10">
          CivicFix is a student project that runs on your own computer. It is not a service of any city. In an emergency, call 112.
        </p>
      </footer>
    </>
  )
}

function Preview() {
  const box = useRef<HTMLDivElement>(null)
  const [near, setNear] = useState(false)
  useEffect(() => {
    let waiting: number | undefined
    const observer = new IntersectionObserver((entries) => {
      if (!entries.some((entry) => entry.isIntersecting)) return
      observer.disconnect()
      // Safari has no requestIdleCallback.
      if ('requestIdleCallback' in window) waiting = requestIdleCallback(() => setNear(true), { timeout: 2000 })
      else setNear(true)
    })
    if (box.current) observer.observe(box.current)
    return () => {
      observer.disconnect()
      if (waiting !== undefined) cancelIdleCallback(waiting)
    }
  }, [])
  const placeholder = <div className="size-full bg-deep-line" />
  return (
    <div ref={box} className="h-72 overflow-hidden rounded-xl border-4 border-on-deep sm:h-96">
      {near ? <Suspense fallback={placeholder}><MapPreview /></Suspense> : placeholder}
    </div>
  )
}

function Totals({ totals }: { totals: PublicTotals | null }) {
  const numbers: [string, number | undefined, string][] = [
    ['Open problems', totals?.open, 'Reported and not repaired yet'],
    ['Waiting for the reporters', totals?.awaiting, 'Repaired, but nobody has confirmed it yet'],
    ['Closed, verified', totals?.verified, 'Confirmed by the people who reported them'],
    ['Closed, not verified', totals?.unverified, 'Too few answers. Not a success'],
  ]
  return (
    <dl className="mt-4 grid grid-cols-2 gap-x-6 gap-y-6 lg:grid-cols-4">
      {numbers.map(([label, value, note]) => (
        <div key={label} className="flex flex-col">
          <dt className="order-2 mt-1 font-semibold">{label}</dt>
          <dd className="font-sign text-display leading-none">{value === undefined ? <span className="text-muted">–</span> : formatNumber(value)}</dd>
          <dd className="order-3 text-caption text-muted">{note}</dd>
        </div>
      ))}
    </dl>
  )
}

/** The steps lie on a road, with its centre line between them. */
function Step({ icon: Icon, title, children, last = false }: { icon: LucideIcon; title: string; children: string; last?: boolean }) {
  return (
    <li className="relative flex gap-4 pb-8 last:pb-0 lg:block lg:pb-0">
      {!last && (
        <span aria-hidden="true" className="absolute top-14 bottom-2 left-[1.4375rem] border-l-4 border-dashed border-marking lg:top-[1.4375rem] lg:right-[-0.75rem] lg:bottom-auto lg:left-16 lg:border-t-4 lg:border-l-0" />
      )}
      <span className="grid size-12 shrink-0 place-items-center rounded-full bg-deep text-on-deep"><Icon className="size-6" aria-hidden="true" /></span>
      <div className="lg:mt-4 lg:pr-4">
        <h3 className="font-sign text-heading">{title}</h3>
        <p className="mt-1 text-muted">{children}</p>
      </div>
    </li>
  )
}

function Ending({ icon: Icon, title, badge, children }: { icon: LucideIcon; title: string; badge: React.ReactNode; children: string }) {
  return (
    <li className="grid gap-x-6 gap-y-2 py-4 sm:grid-cols-[1.5rem_minmax(0,1fr)_13rem] sm:items-center">
      <Icon className="hidden size-6 text-primary sm:block" aria-hidden="true" />
      <p><span className="font-semibold">{title}.</span> <span className="text-muted">{children}</span></p>
      <div>{badge}</div>
    </li>
  )
}

function Fact({ icon: Icon, title, children }: { icon: LucideIcon; title: string; children: string }) {
  return (
    <div>
      <dt className="font-semibold"><Icon className="mb-2 size-6 text-primary" aria-hidden="true" />{title}</dt>
      <dd className="mt-1 text-muted">{children}</dd>
    </div>
  )
}
