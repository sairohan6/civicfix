import { Search } from 'lucide-react'
import { useId, useState, type FormEvent } from 'react'
import type { Department } from '../../api/admin'
import type { Category } from '../../api/reports'
import { Button } from '../../components/Button'
import { Select } from '../../components/Input'
import { severities } from '../../components/severity'
import { sorts, views, type QueueChoice, type View } from './queueChoice'

interface Props {
  choice: QueueChoice
  categories: Category[]
  /** Empty for department admins, who see only their own. */
  departments: Department[]
  onChange: (name: string, value: string) => void
  onReset: () => void
}

export function QueueFilters({ choice, categories, departments, onChange, onReset }: Props) {
  const more = [choice.department, choice.category, choice.severity, choice.overdue].filter(Boolean).length
  return (
    <div className="space-y-3">
      <div role="group" aria-label="Show" className="-mx-5 flex gap-1 overflow-x-auto px-5 lg:mx-0 lg:flex-wrap lg:px-0">
        {(Object.keys(views) as View[]).map((key) => (
          <button key={key} type="button" aria-pressed={choice.view === key} onClick={() => onChange('show', key)}
            className="min-h-11 shrink-0 rounded-lg px-3 font-semibold whitespace-nowrap text-muted hover:bg-primary-tint aria-pressed:bg-primary aria-pressed:text-on-primary">
            {views[key].label}
          </button>
        ))}
      </div>
      <div className="grid gap-3 sm:flex sm:items-end">
        <SearchBox key={choice.q} text={choice.q} onSearch={(q) => onChange('q', q)} />
        <div className="sm:w-44">
          <Select label="Sort by" value={choice.sort} onChange={(event) => onChange('sort', event.target.value)}>
            {Object.entries(sorts).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </Select>
        </div>
      </div>
      <details open={more > 0} className="group">
        <summary className="inline-flex min-h-11 items-center font-semibold text-primary hover:underline">
          More filters{more > 0 && ` (${more} on)`}
        </summary>
        <div className="mt-1 grid items-end gap-3 sm:grid-cols-2 xl:grid-cols-4">
          {departments.length > 0 && (
            <Select label="Department" value={choice.department} onChange={(event) => onChange('department', event.target.value)}>
              <option value="">All departments</option>
              {departments.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
            </Select>
          )}
          <Select label="Category" value={choice.category} onChange={(event) => onChange('category', event.target.value)}>
            <option value="">All categories</option>
            {categories.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
          </Select>
          <Select label="Severity" value={choice.severity} onChange={(event) => onChange('severity', event.target.value)}>
            <option value="">Any severity</option>
            {severities.map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
          </Select>
          <label className="flex min-h-12 items-center gap-3 font-semibold">
            <input type="checkbox" className="size-5 accent-primary" checked={choice.overdue} onChange={(event) => onChange('overdue', event.target.checked ? 'yes' : '')} />
            Only overdue
          </label>
        </div>
        {more > 0 && <Button variant="quiet" className="mt-2 px-2" onClick={onReset}>Clear filters</Button>}
      </details>
    </div>
  )
}

function SearchBox({ text, onSearch }: { text: string; onSearch: (text: string) => void }) {
  const id = useId()
  const [value, setValue] = useState(text)
  function search(event: FormEvent) {
    event.preventDefault()
    onSearch(value.trim())
  }
  return (
    <form role="search" onSubmit={search} className="min-w-0 flex-1">
      <label htmlFor={id} className="block font-semibold">Search</label>
      <div className="mt-1.5 flex">
        <input id={id} type="search" value={value} placeholder="Number, or words from a report"
          onChange={(event) => { setValue(event.target.value); if (!event.target.value && text) onSearch('') }}
          className="min-h-12 w-full min-w-0 rounded-l-lg border border-r-0 border-control bg-surface px-3 placeholder:text-muted" />
        <button type="submit" aria-label="Search" className="grid w-12 shrink-0 place-items-center rounded-r-lg bg-primary text-on-primary hover:bg-primary-strong">
          <Search className="size-5" aria-hidden="true" />
        </button>
      </div>
    </form>
  )
}
