import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach } from 'vitest'

afterEach(cleanup)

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
