import { readFileSync } from 'node:fs'
import { describe, expect, test } from 'vitest'

const css = readFileSync('src/index.css', 'utf8')
const read = (text: string) => Object.fromEntries([...text.matchAll(/--color-([\w-]+): (#[0-9a-f]{6});/g)].map((m) => [m[1], m[2]]))
const [light, dark] = css.split("[data-theme='dark'] {", 2).map(read)
const themes: Record<string, Record<string, string>> = { light, dark: { ...light, ...dark } }

function luminance(hex: string) {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const c = parseInt(hex.slice(i, i + 2), 16) / 255
    return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

function contrast(theme: string, a: string, b: string) {
  const [high, low] = [luminance(themes[theme][a]), luminance(themes[theme][b])].sort((x, y) => y - x)
  return (high + 0.05) / (low + 0.05)
}

const statuses = Object.keys(light).filter((name) => `${name}-tint` in light)

const pairs = [
  ...statuses.map((name) => [name, `${name}-tint`]),
  ['ink', 'canvas'], ['ink', 'surface'], ['muted', 'canvas'], ['muted', 'surface'], ['primary', 'canvas'], ['primary', 'surface'],
  ['danger', 'canvas'], ['danger', 'surface'], ['on-primary', 'primary'], ['on-primary', 'primary-strong'], ['on-primary', 'danger'],
  ['on-deep', 'deep'], ['on-deep-muted', 'deep'], ['on-deep', 'deep-line'], ['ink', 'danger-tint'], ['ink', 'primary-tint'],
  ['muted', 'primary-tint'], ['ink', 'resolved-tint'],
]

describe.each(['light', 'dark'])('%s theme', (theme) => {
  test.each(pairs)('%s text is readable on %s', (text, background) => {
    expect(contrast(theme, text, background)).toBeGreaterThanOrEqual(4.5)
  })

  test('input borders are visible', () => {
    expect(contrast(theme, 'control', 'surface')).toBeGreaterThanOrEqual(3)
    expect(contrast(theme, 'control', 'canvas')).toBeGreaterThanOrEqual(3)
  })
})

test('the dark theme changes every colour that is not the same in both', () => {
  const same = ['deep', 'deep-line', 'on-deep', 'on-deep-muted', 'marking']
  expect(Object.keys(light).filter((name) => !(name in dark))).toEqual(same)
})
