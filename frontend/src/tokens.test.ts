import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'

const css = readFileSync('src/index.css', 'utf8')
const tokens = Object.fromEntries([...css.matchAll(/--color-([\w-]+): (#[0-9a-f]{6});/g)].map((m) => [m[1], m[2]]))

function luminance(hex: string) {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const c = parseInt(hex.slice(i, i + 2), 16) / 255
    return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

function contrast(a: string, b: string) {
  const [light, dark] = [luminance(tokens[a]), luminance(tokens[b])].sort((x, y) => y - x)
  return (light + 0.05) / (dark + 0.05)
}

const statuses = Object.keys(tokens).filter((name) => `${name}-tint` in tokens)

test.each([
  ...statuses.map((name) => [name, `${name}-tint`]),
  ['ink', 'canvas'], ['muted', 'canvas'], ['muted', 'surface'], ['primary', 'canvas'], ['danger', 'canvas'],
  ['on-primary', 'primary'], ['on-primary', 'primary-strong'], ['on-primary-muted', 'primary'],
  ['on-primary', 'danger'], ['ink', 'danger-tint'], ['muted', 'primary-tint'],
])('%s text is readable on %s', (text, background) => {
  expect(contrast(text, background)).toBeGreaterThanOrEqual(4.5)
})

test('input borders are visible', () => {
  expect(contrast('control', 'surface')).toBeGreaterThanOrEqual(3)
})
