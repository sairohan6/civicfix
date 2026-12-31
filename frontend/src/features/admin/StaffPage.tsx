import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { getDepartments, getStaff, setRole, type Department, type StaffMember } from '../../api/admin'
import type { Role, User } from '../../api/client'
import { toProblem } from '../../api/problem'
import { useLoaded } from '../../api/useLoaded'
import { useSession } from '../../auth/session'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { EmptyState } from '../../components/EmptyState'
import { Input, Select } from '../../components/Input'
import { PageHeader } from '../../components/PageHeader'
import { roleNames } from '../../components/roleNames'
import { CardListSkeleton } from '../../components/Skeleton'
import { useToast } from '../../components/toast'

export function StaffPage() {
  const { user } = useSession()
  const { data: staff, failure, reload } = useLoaded(getStaff)
  const { data: departments, failure: departmentsFailure, reload: reloadDepartments } = useLoaded(getDepartments)
  if (!user) return null
  const problem = failure ?? departmentsFailure

  return (
    <div className="mx-auto max-w-3xl px-5 py-6 lg:px-10 lg:py-10">
      <Link to="/admin" className="inline-block py-2.5 font-semibold text-primary underline">Back to the queue</Link>
      <PageHeader title="Staff" />
      <div className="mt-5">
        {problem ? (
          <EmptyState title="The staff list did not load"
            action={<Button variant="secondary" onClick={() => { reload(); reloadDepartments() }}>Try again</Button>}>
            <p role="alert">{problem}</p>
          </EmptyState>
        ) : staff && departments ? (
          <>
            <GiveRole me={user} departments={departments} onDone={reload} />
            <h2 className="mt-8 mb-3 text-heading">Current staff</h2>
            <ul className="space-y-3">
              {staff.map((person) => (
                <li key={person.id}><Person person={person} me={user} departments={departments} onDone={reload} /></li>
              ))}
            </ul>
          </>
        ) : (
          <CardListSkeleton label="Loading the staff" />
        )}
      </div>
    </div>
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
          hint="They must have registered first. They see the change after reloading the app."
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
  const removable = person.role === 'WORKER' || (person.role === 'DEPT_ADMIN' && me.role === 'SUPER_ADMIN')

  async function remove() {
    setBusy(true)
    try {
      await setRole(person.email, 'CITIZEN', null)
      showToast(`${person.fullName} is a citizen again.`)
      onDone()
    } catch (error) {
      showToast(toProblem(error).message, 'error')
    }
    setBusy(false)
  }

  return (
    <Card className="sm:flex sm:items-center sm:justify-between sm:gap-4">
      <div className="min-w-0">
        <h3 className="font-semibold break-words">{person.fullName}{person.id === me.id && ' (you)'}</h3>
        <p className="text-caption break-words text-muted">{person.email}</p>
        <p className="mt-1 text-caption text-muted">
          {[
            roleNames[person.role],
            departments.find((d) => d.id === person.departmentId)?.name,
            person.role === 'WORKER' && `${person.activeTasks} ${person.activeTasks === 1 ? 'task' : 'tasks'}`,
          ].filter(Boolean).join(' · ')}
        </p>
      </div>
      {removable && (
        <Button variant="secondary" className="mt-3 shrink-0 sm:mt-0" disabled={busy} onClick={remove}>
          Remove role<span className="sr-only"> of {person.fullName}</span>
        </Button>
      )}
    </Card>
  )
}
