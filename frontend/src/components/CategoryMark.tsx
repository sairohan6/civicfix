import { createElement } from 'react'
import { categoryIcon } from './categoryIcon'

export function CategoryMark({ name, className = '' }: { name: string; className?: string }) {
  return (
    <span aria-hidden="true" className={`grid size-11 shrink-0 place-items-center rounded-lg bg-primary-tint text-primary ${className}`}>
      {createElement(categoryIcon(name), { className: 'size-6' })}
    </span>
  )
}
