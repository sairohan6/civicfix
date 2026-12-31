import type { Department } from './admin'
import { api } from './client'

export interface CategoryRules {
  name: string
  departmentId: number
  duplicateRadiusM: number
  slaHours: number
  /** 0 is harmless, 1 is dangerous. */
  safetyWeight: number
}

export type FullCategory = CategoryRules & { id: number }

export async function getFullCategories(signal?: AbortSignal): Promise<FullCategory[]> {
  return (await api.get<FullCategory[]>('/admin/categories', { signal })).data
}

/** Without an id it adds a new one. */
export async function saveCategory(id: number | null, rules: CategoryRules) {
  await (id === null ? api.post('/admin/categories', rules) : api.put(`/admin/categories/${id}`, rules))
}

export async function saveDepartment(id: number | null, name: string): Promise<Department> {
  const answer = id === null
    ? await api.post<Department>('/admin/departments', { name })
    : await api.put<Department>(`/admin/departments/${id}`, { name })
  return answer.data
}
