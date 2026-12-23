import { api } from './client'
import type { AuthSession, LoginInput, RegisterInput, Role, User } from '../types/auth.types'
import type { Page } from '../types/event.types'

export const authApi = {
  login: async (input: LoginInput) =>
    (await api.post<AuthSession>('/api/auth/login', input, { skipSession: true })).data,
  register: async (input: RegisterInput) =>
    (await api.post<AuthSession>('/api/auth/register', input, { skipSession: true })).data,
  google: async (idToken: string, existingPassword?: string) =>
    (await api.post<AuthSession>('/api/auth/google', { idToken, existingPassword }, { skipSession: true })).data,
  logout: async (refreshToken: string) => {
    await api.post('/api/auth/logout', { refreshToken }, { skipSession: true })
  },
  users: async (page: number, signal?: AbortSignal) =>
    (await api.get<Page<User>>('/api/admin/users', { params: { page }, signal })).data,
  role: async (id: string, role: Role) =>
    (await api.patch<User>(`/api/admin/users/${id}/role`, { role })).data,
}
