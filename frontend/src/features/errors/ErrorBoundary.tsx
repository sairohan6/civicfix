import { Component, type ReactNode } from 'react'
import { Button } from '../../components/Button'

/** The last resort for a mistake in our code, or for a page file that no longer exists after an update. */
export class ErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  render() {
    if (!this.state.failed) return this.props.children
    return (
      <main className="mx-auto max-w-xl px-5 py-16">
        <h1 className="text-title">Something went wrong</h1>
        <p role="alert" className="mt-2 text-muted">
          This page stopped working. Reloading usually helps. A report you have started is still saved on this device.
        </p>
        <Button className="mt-5" onClick={() => location.assign('/')}>Reload CivicFix</Button>
      </main>
    )
  }
}
