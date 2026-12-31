import type { Role } from '../api/client'

export const roleNames: Record<Role, string> = {
  CITIZEN: 'Citizen',
  WORKER: 'Worker',
  DEPT_ADMIN: 'Department admin',
  SUPER_ADMIN: 'Super admin',
}
