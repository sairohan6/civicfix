import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { register } from '../../api/auth'
import { toProblem, type Problem } from '../../api/problem'
import { useSession } from '../../auth/session'
import { Button } from '../../components/Button'
import { Field } from '../../components/Field'
import { AuthLayout } from './AuthLayout'

export function RegisterPage() {
  const { signIn } = useSession()
  const navigate = useNavigate()
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [problem, setProblem] = useState<Problem | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setProblem(null)
    try {
      await register({ fullName, email, password })
    } catch (error) {
      setProblem(toProblem(error))
      setBusy(false)
      return
    }
    try {
      await signIn({ email, password })
    } catch {
      // The account exists now, so submitting this form again could only fail.
      navigate('/login')
    }
  }

  return (
    <AuthLayout title="Create your account" error={problem?.message}>
      <form onSubmit={submit} className="mt-6 space-y-4">
        <Field label="Full name" autoComplete="name" required maxLength={100} value={fullName}
          onChange={(e) => setFullName(e.target.value)} error={problem?.fields.fullName} />
        <Field label="Email" type="email" autoComplete="email" required value={email}
          onChange={(e) => setEmail(e.target.value)} error={problem?.fields.email} />
        <Field label="Password" type="password" autoComplete="new-password" required minLength={8}
          hint="At least 8 characters." value={password}
          onChange={(e) => setPassword(e.target.value)} error={problem?.fields.password} />
        <Button type="submit" disabled={busy}>{busy ? 'Creating account…' : 'Create account'}</Button>
      </form>
      <p className="mt-6 text-sm text-slate-700">
        Already have an account?{' '}
        <Link to="/login" className="font-medium text-teal-800 underline">Sign in</Link>
      </p>
    </AuthLayout>
  )
}
