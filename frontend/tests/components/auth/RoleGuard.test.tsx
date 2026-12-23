import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, expect, it } from 'vitest'
import { RoleGuard } from '../../../src/features/auth/RoleGuard'
import { useAuthStore } from '../../../src/store/useAuthStore'
import type { AuthSession, Role } from '../../../src/types/auth.types'

afterEach(() => useAuthStore.getState().setSession(null))

function sessionFor(role: Role): AuthSession {
  return {
    accessToken: 'test-access-token',
    refreshToken: 'test-refresh-token',
    user: {
      id: 'test-user', email: 'test@example.test', fullName: 'Test User',
      role, enabled: true, authProvider: 'LOCAL', phoneNumber: null, avatarUrl: null,
    },
  }
}

function open() {
  render(<MemoryRouter initialEntries={['/admin']}><Routes>
    <Route path="/login" element={<h1>Sign in</h1>} />
    <Route element={<RoleGuard allowedRoles={['ROLE_ADMIN']} />}><Route path="/admin" element={<h1>Admin portal</h1>} /></Route>
  </Routes></MemoryRouter>)
}
it('sends guests to sign in', () => { open(); expect(screen.getByText('Sign in')).toBeTruthy() })
it('blocks attendees', () => {
  useAuthStore.getState().setSession(sessionFor('ROLE_ATTENDEE'))
  open()
  expect(screen.getByText('Access restricted')).toBeTruthy()
})
it('allows the admin role', () => {
  useAuthStore.getState().setSession(sessionFor('ROLE_ADMIN'))
  open()
  expect(screen.getByText('Admin portal')).toBeTruthy()
})
