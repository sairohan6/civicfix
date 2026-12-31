import { Monitor, Moon, Sun } from 'lucide-react'
import { useState } from 'react'
import { chooseTheme, savedTheme, type Theme } from './theme'

const choices = [
  { value: 'system', label: 'Like the device', icon: Monitor },
  { value: 'light', label: 'Light', icon: Sun },
  { value: 'dark', label: 'Dark', icon: Moon },
] as const

export function ThemeChoice() {
  const [theme, setTheme] = useState<Theme>(savedTheme)
  return (
    <fieldset>
      <legend className="font-semibold">Colours</legend>
      <div className="mt-2 grid gap-2 sm:grid-cols-3">
        {choices.map(({ value, label, icon: Icon }) => (
          <label key={value} className="flex min-h-12 items-center gap-3 rounded-lg border border-control px-3 has-checked:border-primary has-checked:bg-primary-tint has-checked:font-semibold has-focus-visible:outline-3 has-focus-visible:outline-offset-2 has-focus-visible:outline-primary">
            <input type="radio" name="theme" className="sr-only" checked={theme === value}
              onChange={() => { chooseTheme(value); setTheme(value) }} />
            <Icon className="size-5 text-primary" aria-hidden="true" />{label}
          </label>
        ))}
      </div>
    </fieldset>
  )
}
