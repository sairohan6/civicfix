import type { Category } from '../../api/reports'
import { CategoryMark } from '../../components/CategoryMark'
import { FieldGroup } from '../../components/FieldShell'

interface Props {
  categories: Category[]
  value: string
  onChange: (categoryId: string) => void
  error?: string
}

export function CategoryChoice({ categories, value, onChange, error }: Props) {
  return (
    <FieldGroup id="category" label="What is the problem?" error={error}>
      <div className="mt-3 grid gap-2 sm:grid-cols-2">
        {categories.map(({ id, name }) => (
          <label key={id} className="flex min-h-14 items-center gap-3 rounded-lg border border-control bg-surface p-2 pr-4 hover:bg-canvas has-checked:border-primary has-checked:bg-primary-tint has-focus-visible:outline-3 has-focus-visible:outline-offset-2 has-focus-visible:outline-primary">
            <CategoryMark name={name} />
            <span className="flex-1 font-semibold">{name}</span>
            <input type="radio" name="category" className="size-5 shrink-0 accent-primary" checked={value === String(id)} onChange={() => onChange(String(id))} />
          </label>
        ))}
      </div>
    </FieldGroup>
  )
}
