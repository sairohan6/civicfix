import { authClient, type Session, type User } from './client'

export interface Credentials {
  email: string
  password: string
}

export interface Registration extends Credentials {
  fullName: string
}

export async function register(body: Registration): Promise<User> {
  return (await authClient.post<User>('/register', body)).data
}

export async function login(body: Credentials): Promise<Session> {
  return (await authClient.post<Session>('/login', body)).data
}

export async function logout(): Promise<void> {
  await authClient.post('/logout')
}
