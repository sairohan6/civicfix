import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { toProblem, type Problem } from '../../api/problem'
import { useSession } from '../../auth/session'
import { Button } from '../../components/Button'
import { Field } from '../../components/Field'
import { AuthLayout } from './AuthLayout'

export function LoginPage() {
  const { signIn } = useSession()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [problem, setProblem] = useState<Problem | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setProblem(null)
    try {
      await signIn({ email, password }) // The route guard then moves on to the home page.
    } catch (error) {
      setProblem(toProblem(error))
      setBusy(false)
    }
  }

  return (
    <AuthLayout title="Sign in" error={problem?.message}>
      <form onSubmit={submit} className="mt-6 space-y-4">
        <Field label="Email" type="email" autoComplete="email" required value={email}
          onChange={(e) => setEmail(e.target.value)} error={problem?.fields.email} />
        <Field label="Password" type="password" autoComplete="current-password" required value={password}
          onChange={(e) => setPassword(e.target.value)} error={problem?.fields.password} />
        <Button type="submit" disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</Button>
      </form>
      <p className="mt-6 text-sm text-slate-700">
        New here?{' '}
        <Link to="/register" className="font-medium text-teal-800 underline">Create an account</Link>
      </p>
    </AuthLayout>
  )
}
