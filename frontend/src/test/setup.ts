import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach } from 'vitest'
import { configure } from '@testing-library/react'

// Pages load when they are first opened, which takes over a second on a busy computer.
configure({ asyncUtilTimeout: 5000 })

afterEach(() => {
  cleanup()
  localStorage.clear()
})

window.scrollTo = () => {} // jsdom has none

// Every test starts on a phone. jsdom would match everything.
window.matchMedia = (media) => ({ matches: false, media, addEventListener() {}, removeEventListener() {} }) as unknown as MediaQueryList

// jsdom has no layout, so everything counts as visible.
globalThis.IntersectionObserver = class {
  private readonly callback: IntersectionObserverCallback
  constructor(callback: IntersectionObserverCallback) {
    this.callback = callback
  }
  observe() {
    this.callback([{ isIntersecting: true } as IntersectionObserverEntry], this as unknown as IntersectionObserver)
  }
  disconnect() {}
} as unknown as typeof IntersectionObserver

// Vitest's version cannot read jsdom files.
URL.createObjectURL = () => 'blob:test'
URL.revokeObjectURL = () => {}
