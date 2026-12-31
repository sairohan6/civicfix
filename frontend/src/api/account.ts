import { api, type Session, type User } from './client'

export async function rename(fullName: string): Promise<User> {
  return (await api.post<User>('/account/name', { fullName })).data
}

/** Answers with a new session, because every earlier one has just ended. */
export async function changePassword(currentPassword: string, newPassword: string): Promise<Session> {
  return (await api.post<Session>('/account/password', { currentPassword, newPassword })).data
}
