export type Theme = 'system' | 'light' | 'dark'

const key = 'civicfix-theme'

export function savedTheme(): Theme {
  try {
    const saved = localStorage.getItem(key)
    return saved === 'light' || saved === 'dark' ? saved : 'system'
  } catch {
    return 'system'
  }
}

/** public/theme.js listens and changes the page, also when the system changes later. */
export function chooseTheme(theme: Theme) {
  try {
    if (theme === 'system') localStorage.removeItem(key)
    else localStorage.setItem(key, theme)
  } catch {
    // Storage is blocked, so the choice cannot be kept.
  }
  dispatchEvent(new Event(key))
}
