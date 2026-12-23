export const roles = ['ROLE_ATTENDEE', 'ROLE_ORGANIZER', 'ROLE_VENUE_STAFF', 'ROLE_ADMIN'] as const
export type Role = typeof roles[number]
export interface User {
  id: string; email: string; fullName: string; role: Role; enabled: boolean
  phoneNumber: string | null; avatarUrl: string | null; authProvider: 'LOCAL' | 'GOOGLE'
}
export interface AuthSession { accessToken: string; refreshToken: string; user: User }
export interface LoginInput { email: string; password: string }
export interface RegisterInput extends LoginInput { fullName: string }
