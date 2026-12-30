import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { toProblem, type Problem } from '../../api/problem'
import { useSession } from '../../auth/session'
import { Button } from '../../components/Button'
import { Input } from '../../components/Input'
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
      <form onSubmit={submit} className="mt-6 space-y-5">
        <Input label="Email" type="email" autoComplete="email" required value={email}
          onChange={(e) => setEmail(e.target.value)} error={problem?.fields.email} />
        <Input label="Password" type="password" autoComplete="current-password" required value={password}
          onChange={(e) => setPassword(e.target.value)} error={problem?.fields.password} />
        <Button type="submit" className="w-full" disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</Button>
      </form>
      <p className="mt-6 text-muted">
        New here?{' '}
        <Link to="/register" className="inline-block py-3 font-semibold text-primary underline">Create an account</Link>
      </p>
      <p className="text-muted">
        Just looking?{' '}
        <Link to="/map" className="inline-block py-3 font-semibold text-primary underline">See the public map</Link>
      </p>
    </AuthLayout>
  )
}
