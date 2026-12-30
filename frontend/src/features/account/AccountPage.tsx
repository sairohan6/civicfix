import { LogOut } from 'lucide-react'
import { useState } from 'react'
import type { Role } from '../../api/client'
import { toProblem } from '../../api/problem'
import { useSession } from '../../auth/session'
import { Button } from '../../components/Button'
import { Card } from '../../components/Card'
import { PageHeader } from '../../components/PageHeader'
import { useToast } from '../../components/toast'

const roleNames: Record<Role, string> = {
  CITIZEN: 'Citizen',
  WORKER: 'Worker',
  DEPT_ADMIN: 'Department admin',
  SUPER_ADMIN: 'Super admin',
}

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
    <div className="mx-auto max-w-3xl px-5 py-6 lg:px-10 lg:py-10">
      <PageHeader title="Account" />
      <Card className="mt-5">
        <dl className="grid gap-4 sm:grid-cols-[8rem_minmax(0,1fr)]">
          <Detail label="Name" value={user.fullName} />
          <Detail label="Email" value={user.email} />
          <Detail label="Role" value={roleNames[user.role]} />
        </dl>
      </Card>
      <Button variant="secondary" className="mt-5 w-full sm:w-auto" disabled={busy} onClick={leave}>
        <LogOut className="size-5" aria-hidden="true" />Sign out
      </Button>
    </div>
  )
}

function Detail({ label, value }: { label: string; value: string }) {
  return (
    <div className="sm:contents">
      <dt className="text-muted">{label}</dt>
      <dd className="font-semibold break-words">{value}</dd>
    </div>
  )
}
