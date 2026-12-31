import { Pencil, Plus } from 'lucide-react'
import { useState, type FormEvent, type ReactNode } from 'react'
import { getDepartments, type Department } from '../../api/admin'
import { getFullCategories, saveCategory, saveDepartment, type FullCategory } from '../../api/catalog'
import { toProblem } from '../../api/problem'
import { useLoaded } from '../../api/useLoaded'
import { Button } from '../../components/Button'
import { CategoryMark } from '../../components/CategoryMark'
import { LoadFailure } from '../../components/EmptyState'
import { Input, Select } from '../../components/Input'
import { Page } from '../../components/Page'
import { PageHeader } from '../../components/PageHeader'
import { CardListSkeleton } from '../../components/Skeleton'
import { useToast } from '../../components/toast'
import { AdminTabs } from './AdminTabs'

const safetyLevels = [
  { value: 0.1, label: 'Low, mostly a nuisance' },
  { value: 0.3, label: 'Some' },
  { value: 0.5, label: 'Medium' },
  { value: 0.7, label: 'High' },
  { value: 0.9, label: 'Very high, can injure someone' },
]

/** Which form is open: "new", an id, or none. */
type Editing = 'new' | number | null

export function SetupPage() {
  const { data: departments, failure, reload } = useLoaded(getDepartments)
  const { data: categories, failure: categoriesFailure, reload: reloadCategories } = useLoaded(getFullCategories)
  const problem = failure ?? categoriesFailure
  function again() {
    reload()
    reloadCategories()
  }
  return (
    <Page>
      <AdminTabs />
      <PageHeader title="Setup">
        <p>Changes apply to new reports. Existing issues keep their department and deadline.</p>
      </PageHeader>
      <div className="mt-6">
        {problem ? <LoadFailure title="The setup did not load" message={problem} onRetry={again} />
          : departments && categories ? (
            <div className="space-y-10">
              <Departments departments={departments} onDone={again} />
              <Categories categories={categories} departments={departments} onDone={again} />
            </div>
          )
          : <CardListSkeleton label="Loading the setup" />}
      </div>
    </Page>
  )
}

function Section({ title, add, editing, onAdd, form, children }: {
  title: string
  add: string
  editing: Editing
  onAdd: () => void
  form: ReactNode
  children: ReactNode
}) {
  return (
    <section>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-heading">{title}</h2>
        {editing !== 'new' && <Button variant="secondary" onClick={onAdd}><Plus className="size-5" aria-hidden="true" />{add}</Button>}
      </div>
      {editing === 'new' && <div className="mt-3 rounded-xl border border-primary bg-surface p-5">{form}</div>}
      <ul className="mt-3 divide-y divide-line overflow-hidden rounded-xl border border-line bg-surface">{children}</ul>
    </section>
  )
}

function Departments({ departments, onDone }: { departments: Department[]; onDone: () => void }) {
  const [editing, setEditing] = useState<Editing>(null)
  const close = () => setEditing(null)
  return (
    <Section title="Departments" add="Add a department" editing={editing} onAdd={() => setEditing('new')}
      form={<DepartmentForm onDone={onDone} onClose={close} />}>
      {departments.map((department) => (
        <li key={department.id} className="px-4 py-2">
          {editing === department.id ? <div className="py-3"><DepartmentForm department={department} onDone={onDone} onClose={close} /></div> : (
            <div className="flex items-center justify-between gap-3">
              <span className="font-semibold">{department.name}</span>
              <EditButton name={department.name} onClick={() => setEditing(department.id)} />
            </div>
          )}
        </li>
      ))}
    </Section>
  )
}

function DepartmentForm({ department, onDone, onClose }: { department?: Department; onDone: () => void; onClose: () => void }) {
  const [name, setName] = useState(department?.name ?? '')
  return (
    <SaveForm onDone={onDone} onClose={onClose} submit={() => saveDepartment(department?.id ?? null, name)}>
      {(errors) => (
        <Input label="Name of the department" autoFocus maxLength={60} value={name} error={errors.name}
          hint={department ? undefined : 'Then give someone the role of its admin, under People.'} onChange={(event) => setName(event.target.value)} />
      )}
    </SaveForm>
  )
}

function Categories({ categories, departments, onDone }: { categories: FullCategory[]; departments: Department[]; onDone: () => void }) {
  const [editing, setEditing] = useState<Editing>(null)
  const close = () => setEditing(null)
  return (
    <Section title="Categories" add="Add a category" editing={editing} onAdd={() => setEditing('new')}
      form={<CategoryForm departments={departments} onDone={onDone} onClose={close} />}>
      {categories.map((category) => (
        <li key={category.id} className="p-4">
          {editing === category.id ? <CategoryForm category={category} departments={departments} onDone={onDone} onClose={close} /> : (
            <div className="flex items-center gap-4">
              <CategoryMark name={category.name} className="hidden sm:grid" />
              <div className="min-w-0 flex-1">
                <p className="font-semibold">{category.name}</p>
                <p className="text-caption text-muted">
                  {departments.find((d) => d.id === category.departmentId)?.name} · repair within {hours(category.slaHours)} · reports
                  within {category.duplicateRadiusM} m may be the same · safety risk {Math.round(category.safetyWeight * 100)}%
                </p>
              </div>
              <EditButton name={category.name} onClick={() => setEditing(category.id)} />
            </div>
          )}
        </li>
      ))}
    </Section>
  )
}

function CategoryForm({ category, departments, onDone, onClose }: {
  category?: FullCategory
  departments: Department[]
  onDone: () => void
  onClose: () => void
}) {
  const [name, setName] = useState(category?.name ?? '')
  const [department, setDepartment] = useState(category ? String(category.departmentId) : '')
  const [slaHours, setSlaHours] = useState(String(category?.slaHours ?? 72))
  const [radius, setRadius] = useState(String(category?.duplicateRadiusM ?? 30))
  const [safety, setSafety] = useState(category?.safetyWeight ?? 0.5)
  // A category can hold a value between the levels; it stays unless someone changes it.
  const levels = safetyLevels.some(({ value }) => value === safety) ? safetyLevels : [...safetyLevels, { value: safety, label: `${Math.round(safety * 100)}%` }]
  return (
    <SaveForm onDone={onDone} onClose={onClose} submit={() => saveCategory(category?.id ?? null, {
      name, departmentId: Number(department) || 0, slaHours: Number(slaHours), duplicateRadiusM: Number(radius), safetyWeight: safety,
    })}>
      {(errors) => (
        <>
          <div className="grid gap-4 sm:grid-cols-2">
            <Input label="Name of the category" autoFocus maxLength={60} value={name} error={errors.name} onChange={(event) => setName(event.target.value)} />
            <Select label="Department" value={department} error={errors.departmentId} onChange={(event) => setDepartment(event.target.value)}>
              <option value="" disabled>Choose a department</option>
              {departments.map(({ id, name: label }) => <option key={id} value={id}>{label}</option>)}
            </Select>
            <Input label="Hours to repair it" type="number" min={1} max={8760} value={slaHours} error={errors.slaHours}
              hint="After this the issue is overdue." onChange={(event) => setSlaHours(event.target.value)} />
            <Input label="Same problem within (metres)" type="number" min={5} max={500} value={radius} error={errors.duplicateRadiusM}
              hint="Reports this close are suggested to each other." onChange={(event) => setRadius(event.target.value)} />
          </div>
          <Select label="Safety risk" value={safety} error={errors.safetyWeight} hint="Raises the priority of its issues."
            onChange={(event) => setSafety(Number(event.target.value))}>
            {levels.map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
          </Select>
        </>
      )}
    </SaveForm>
  )
}

function SaveForm({ submit, onDone, onClose, children }: {
  submit: () => Promise<unknown>
  onDone: () => void
  onClose: () => void
  children: (errors: Record<string, string>) => ReactNode
}) {
  const showToast = useToast()
  const [busy, setBusy] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [failure, setFailure] = useState<string | null>(null)

  async function save(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setErrors({})
    setFailure(null)
    try {
      await submit()
      showToast('Saved.')
      onDone()
      onClose()
    } catch (error) {
      const { message, fields } = toProblem(error)
      setErrors(fields)
      if (Object.keys(fields).length === 0) setFailure(message)
      setBusy(false)
    }
  }

  return (
    <form noValidate onSubmit={save} className="space-y-4">
      {children(errors)}
      {failure && <p role="alert" className="font-semibold text-danger">{failure}</p>}
      <div className="flex flex-wrap gap-3">
        <Button type="submit" disabled={busy}>{busy ? 'Saving…' : 'Save'}</Button>
        <Button variant="secondary" disabled={busy} onClick={onClose}>Cancel</Button>
      </div>
    </form>
  )
}

function EditButton({ name, onClick }: { name: string; onClick: () => void }) {
  return (
    <Button variant="quiet" className="px-3" aria-label={`Edit ${name}`} onClick={onClick}>
      <Pencil className="size-4" aria-hidden="true" />Edit
    </Button>
  )
}

function hours(value: number) {
  return value % 24 === 0 && value >= 48 ? `${value / 24} days` : value === 1 ? '1 hour' : `${value} hours`
}
