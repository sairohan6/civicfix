import { Search } from 'lucide-react'
import { useId, useState, type FormEvent } from 'react'
import { getDepartments, getStaff, setEnabled, setRole, type Department, type StaffMember } from '../../api/admin'
import type { Role, User } from '../../api/client'
import { toProblem } from '../../api/problem'
import { useLoaded } from '../../api/useLoaded'
import { useSession } from '../../auth/session'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { EmptyState, LoadFailure } from '../../components/EmptyState'
import { count } from '../../components/formatDate'
import { Input, Select } from '../../components/Input'
import { Page } from '../../components/Page'
import { PageHeader } from '../../components/PageHeader'
import { roleNames } from '../../components/roleNames'
import { CardListSkeleton } from '../../components/Skeleton'
import { useToast } from '../../components/toast'
import { AdminTabs } from './AdminTabs'

export function StaffPage() {
  const { user } = useSession()
  const { data: staff, failure, reload } = useLoaded(getStaff)
  const { data: departments, failure: departmentsFailure, reload: reloadDepartments } = useLoaded(getDepartments)
  if (!user) return null
  const problem = failure ?? departmentsFailure

  return (
    <Page>
      <AdminTabs />
      <PageHeader title="People">
        <p>{user.role === 'SUPER_ADMIN' ? 'Staff of all departments, and every disabled account.' : 'The staff of your department.'}</p>
      </PageHeader>
      <div className="mt-6">
        {problem ? <LoadFailure title="The list did not load" message={problem} onRetry={() => { reload(); reloadDepartments() }} />
          : staff && departments ? (
            <div className="space-y-8">
              <GiveRole me={user} departments={departments} onDone={reload} />
              <People staff={staff} me={user} departments={departments} onDone={reload} />
              {user.role === 'SUPER_ADMIN' && <DisableByEmail onDone={reload} />}
            </div>
          )
          : <CardListSkeleton label="Loading the people" />}
      </div>
    </Page>
  )
}

function People({ staff, me, departments, onDone }: { staff: StaffMember[]; me: User; departments: Department[]; onDone: () => void }) {
  const id = useId()
  const [text, setText] = useState('')
  const wanted = text.trim().toLowerCase()
  const shown = staff.filter(({ fullName, email }) => `${fullName} ${email}`.toLowerCase().includes(wanted))
  return (
    <section aria-labelledby={`${id}-title`}>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <h2 id={`${id}-title`} className="text-heading">Current staff</h2>
        {staff.length > 5 && (
          <div className="relative w-full sm:w-72">
            <label htmlFor={id} className="sr-only">Find by name or email</label>
            <Search className="pointer-events-none absolute top-3.5 left-3 size-5 text-muted" aria-hidden="true" />
            <input id={id} type="search" value={text} placeholder="Find by name or email" onChange={(event) => setText(event.target.value)}
              className="min-h-12 w-full rounded-lg border border-control bg-surface pr-3 pl-10 placeholder:text-muted" />
          </div>
        )}
      </div>
      {shown.length === 0 ? (
        <div className="mt-3"><EmptyState title="Nobody found"><p>No one in this list has this name or email.</p></EmptyState></div>
      ) : (
        <ul className="mt-3 divide-y divide-line overflow-hidden rounded-xl border border-line bg-surface">
          {shown.map((person) => (
            <li key={person.id}><Person person={person} me={me} departments={departments} onDone={onDone} /></li>
          ))}
        </ul>
      )}
    </section>
  )
}

function GiveRole({ me, departments, onDone }: { me: User; departments: Department[]; onDone: () => void }) {
  const isSuper = me.role === 'SUPER_ADMIN'
  const showToast = useToast()
  const [email, setEmail] = useState('')
  const [role, chooseRole] = useState<Role>('WORKER')
  const [department, setDepartment] = useState(isSuper ? '' : String(me.departmentId))
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [failure, setFailure] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setErrors({})
    setFailure(null)
    try {
      await setRole(email, role, department ? Number(department) : null)
      showToast('The role was given.')
      setEmail('')
      onDone()
    } catch (error) {
      const { message, fields } = toProblem(error)
      setErrors(fields)
      if (Object.keys(fields).length === 0) setFailure(message)
    }
    setBusy(false)
  }

  return (
    <Card>
      <form noValidate onSubmit={submit} className="space-y-4">
        <h2 className="text-heading">{isSuper ? 'Give someone a role' : 'Add a worker'}</h2>
        <Input label="Email" type="email" autoComplete="off" value={email} error={errors.email}
          hint="They must have registered first. They see the change after signing in again."
          onChange={(event) => setEmail(event.target.value)} />
        {isSuper && (
          <div className="grid gap-4 sm:grid-cols-2">
            <Select label="Role" value={role} error={errors.role} onChange={(event) => chooseRole(event.target.value as Role)}>
              <option value="WORKER">{roleNames.WORKER}</option>
              <option value="DEPT_ADMIN">{roleNames.DEPT_ADMIN}</option>
            </Select>
            <Select label="Department" value={department} error={errors.departmentId} onChange={(event) => setDepartment(event.target.value)}>
              <option value="" disabled>Choose a department</option>
              {departments.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
            </Select>
          </div>
        )}
        {failure && <p role="alert" className="font-semibold text-danger">{failure}</p>}
        <Button type="submit" className="w-full sm:w-auto" disabled={busy}>{busy ? 'Saving…' : isSuper ? 'Give role' : 'Add worker'}</Button>
      </form>
    </Card>
  )
}

function Person({ person, me, departments, onDone }: { person: StaffMember; me: User; departments: Department[]; onDone: () => void }) {
  const showToast = useToast()
  const [busy, setBusy] = useState(false)
  const isSuper = me.role === 'SUPER_ADMIN'
  const removable = person.role === 'WORKER' || (person.role === 'DEPT_ADMIN' && isSuper)

  async function change(work: () => Promise<void>, done: string) {
    setBusy(true)
    try {
      await work()
      showToast(done)
      onDone()
    } catch (error) {
      showToast(toProblem(error).message, 'error')
    }
    setBusy(false)
  }

  return (
    <div className="p-4 sm:flex sm:items-center sm:justify-between sm:gap-4">
      <div className="min-w-0">
        <h3 className="font-semibold break-words">
          {person.fullName}{person.id === me.id && ' (you)'}
          {!person.enabled && <span className="ml-2 rounded-md bg-danger-tint px-2 py-0.5 text-caption text-danger">Disabled</span>}
        </h3>
        <p className="text-caption break-words text-muted">{person.email}</p>
        <p className="mt-0.5 text-caption text-muted">
          {[
            roleNames[person.role],
            departments.find((d) => d.id === person.departmentId)?.name,
            person.role === 'WORKER' && count(person.activeTasks, 'task', 'tasks'),
          ].filter(Boolean).join(' · ')}
        </p>
        {!person.enabled && person.activeTasks > 0 && (
          <p className="mt-0.5 text-caption font-semibold text-danger">Give these tasks to someone else.</p>
        )}
      </div>
      <div className="mt-2 flex shrink-0 flex-wrap gap-2 sm:mt-0">
        {removable && person.enabled && (
          <Button variant="quiet" className="px-3" disabled={busy} aria-label={`Remove role of ${person.fullName}`}
            onClick={() => void change(() => setRole(person.email, 'CITIZEN', null), `${person.fullName} is a citizen again.`)}>
            Remove role
          </Button>
        )}
        {isSuper && person.role !== 'SUPER_ADMIN' && (
          person.enabled ? (
            <Button variant="danger" className="px-3" disabled={busy} aria-label={`Disable ${person.fullName}`}
              onClick={() => void change(() => setEnabled(person.email, false), `${person.fullName} is signed out and cannot sign in.`)}>
              Disable
            </Button>
          ) : (
            <Button variant="secondary" className="px-3" disabled={busy} aria-label={`Enable ${person.fullName}`}
              onClick={() => void change(() => setEnabled(person.email, true), `${person.fullName} can sign in again.`)}>
              Enable
            </Button>
          )
        )}
      </div>
    </div>
  )
}

/** Citizens are not listed, so that nobody can browse them. */
function DisableByEmail({ onDone }: { onDone: () => void }) {
  const showToast = useToast()
  const [email, setEmail] = useState('')
  const [problem, setProblem] = useState<string | undefined>()
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setProblem(undefined)
    try {
      await setEnabled(email, false)
      showToast('The account is disabled and signed out.')
      setEmail('')
      onDone()
    } catch (error) {
      const { message, fields } = toProblem(error)
      setProblem(fields.email ?? message)
    }
    setBusy(false)
  }

  return (
    <Card>
      <form noValidate onSubmit={submit} className="space-y-4">
        <h2 className="text-heading">Disable a citizen’s account</h2>
        <Input label="Email of the citizen" type="email" autoComplete="off" value={email} error={problem}
          hint="For spam or abuse. Their reports stay. You can enable the account again from the list above."
          onChange={(event) => setEmail(event.target.value)} />
        <Button type="submit" variant="danger" disabled={busy}>{busy ? 'Saving…' : 'Disable account'}</Button>
      </form>
    </Card>
  )
}
