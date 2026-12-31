import { LogOut } from 'lucide-react'
import { useState, type FormEvent, type ReactNode } from 'react'
import { changePassword, rename } from '../../api/account'
import { toProblem } from '../../api/problem'
import { useSession } from '../../auth/session'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { Input } from '../../components/Input'
import { Page } from '../../components/Page'
import { PageHeader } from '../../components/PageHeader'
import { roleNames } from '../../components/roleNames'
import { ThemeChoice } from '../../components/ThemeChoice'
import { useToast } from '../../components/toast'

export function AccountPage() {
  const { user, signOut } = useSession()
  const showToast = useToast()
  const [busy, setBusy] = useState(false)
  if (!user) return null

  async function leave() {
    setBusy(true)
    try {
      await signOut()
    } catch (error) {
      showToast(toProblem(error).message, 'error')
      setBusy(false)
    }
  }

  return (
    <Page>
      <PageHeader title="Account"
        actions={<Button variant="secondary" disabled={busy} onClick={leave}><LogOut className="size-5" aria-hidden="true" />Sign out</Button>}>
        <p className="break-words">{user.email} · {roleNames[user.role]}</p>
      </PageHeader>
      <div className="mt-6 space-y-5">
        <NameForm />
        <Card><ThemeChoice /></Card>
        <PasswordForm />
      </div>
    </Page>
  )
}

function NameForm() {
  const { user, updateUser } = useSession()
  const [fullName, setFullName] = useState(user?.fullName ?? '')
  return (
    <SmallForm title="Your name" button="Save name" done="Your name was changed." submit={async () => updateUser(await rename(fullName))}>
      {(errors) => (
        <Input label="Full name" autoComplete="name" required maxLength={100} value={fullName} error={errors.fullName}
          hint="Never shown publicly. A worker’s name is shown to the admins of their department."
          onChange={(event) => setFullName(event.target.value)} />
      )}
    </SmallForm>
  )
}

function PasswordForm() {
  const { user, adopt } = useSession()
  const [current, setCurrent] = useState('')
  const [replacement, setReplacement] = useState('')

  async function submit() {
    adopt(await changePassword(current, replacement))
    setCurrent('')
    setReplacement('')
  }

  return (
    <SmallForm title="Password" button="Change password" done="Your password was changed. Your other devices are signed out." submit={submit}>
      {(errors) => (
        <>
          {/* Lets password managers save the new password for the right account. */}
          <input type="hidden" autoComplete="username" value={user?.email ?? ''} readOnly />
          <Input label="Current password" type="password" autoComplete="current-password" required value={current}
            error={errors.currentPassword} onChange={(event) => setCurrent(event.target.value)} />
          <Input label="New password" type="password" autoComplete="new-password" required value={replacement} error={errors.newPassword}
            hint="At least 8 characters. All your other devices will be signed out." onChange={(event) => setReplacement(event.target.value)} />
        </>
      )}
    </SmallForm>
  )
}

function SmallForm({ title, button, done, submit, children }: {
  title: string
  button: string
  done: string
  submit: () => Promise<void>
  children: (errors: Record<string, string>) => ReactNode
}) {
  const showToast = useToast()
  const [busy, setBusy] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [failure, setFailure] = useState<string | null>(null)

  async function send(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setErrors({})
    setFailure(null)
    try {
      await submit()
      showToast(done)
    } catch (error) {
      const { message, fields } = toProblem(error)
      setErrors(fields)
      if (Object.keys(fields).length === 0) setFailure(message)
    }
    setBusy(false)
  }

  return (
    <Card>
      <form noValidate onSubmit={send} className="space-y-4">
        <h2 className="text-heading">{title}</h2>
        {children(errors)}
        {failure && <p role="alert" className="font-semibold text-danger">{failure}</p>}
        <Button type="submit" variant="secondary" disabled={busy}>{busy ? 'Saving…' : button}</Button>
      </form>
    </Card>
  )
}
