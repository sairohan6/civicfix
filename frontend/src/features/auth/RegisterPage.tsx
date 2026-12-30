import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { register } from '../../api/auth'
import { toProblem, type Problem } from '../../api/problem'
import { useSession } from '../../auth/session'
import { Button } from '../../components/Button'
import { Input } from '../../components/Input'
import { useToast } from '../../components/toast'
import { AuthLayout } from './AuthLayout'

export function RegisterPage() {
  const { signIn } = useSession()
  const navigate = useNavigate()
  const showToast = useToast()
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
      showToast('Your account is ready.')
    } catch {
      // The account exists now, so submitting this form again could only fail.
      navigate('/login')
      showToast('Your account is ready. Sign in to continue.')
    }
  }

  return (
    <AuthLayout title="Create your account" error={problem?.message}>
      <form onSubmit={submit} className="mt-6 space-y-5">
        <Input label="Full name" autoComplete="name" required maxLength={100} value={fullName}
          onChange={(e) => setFullName(e.target.value)} error={problem?.fields.fullName} />
        <Input label="Email" type="email" autoComplete="email" required value={email}
          onChange={(e) => setEmail(e.target.value)} error={problem?.fields.email} />
        <Input label="Password" type="password" autoComplete="new-password" required minLength={8}
          hint="At least 8 characters." value={password}
          onChange={(e) => setPassword(e.target.value)} error={problem?.fields.password} />
        <Button type="submit" className="w-full" disabled={busy}>{busy ? 'Creating account…' : 'Create account'}</Button>
      </form>
      <p className="mt-6 text-muted">
        Already have an account?{' '}
        <Link to="/login" className="inline-block py-3 font-semibold text-primary underline">Sign in</Link>
      </p>
    </AuthLayout>
  )
}
