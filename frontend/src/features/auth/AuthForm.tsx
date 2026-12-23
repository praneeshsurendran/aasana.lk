import { useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { useQueryClient } from '@tanstack/react-query'
import { authApi } from '../../api/auth.api'
import { Button } from '../../components/atoms/Button'
import { Input } from '../../components/atoms/Input'
import { FormField } from '../../components/molecules/FormField'
import { GoogleSignInButton } from '../../components/molecules/GoogleSignInButton'
import { AuthLayout } from '../../components/templates/AuthLayout'
import { useAuthStore } from '../../store/useAuthStore'
import { useSeatSelectionStore } from '../../store/useSeatSelectionStore'
import type { AuthSession } from '../../types/auth.types'
import { ApiError } from '../../types/problemDetail.types'
import { loginSchema, registerSchema } from '../../utils/validators'
import { portal } from '../../utils/constants'

export function AuthForm({ register }: { register: boolean }) {
  const navigate = useNavigate()
  const location = useLocation()
  const client = useQueryClient()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [google, setGoogle] = useState<string | null>(null)

  function finish(session: AuthSession) {
    const previous = useAuthStore.getState().session
    if (previous && previous.user.id !== session.user.id) useSeatSelectionStore.getState().reset()
    client.clear()
    useAuthStore.getState().setSession(session)
    const back: unknown = location.state?.returnTo
    navigate(typeof back === 'string' && back.startsWith('/') && !back.startsWith('//') && !back.includes('\\')
      ? back : session.user.role === 'ROLE_ATTENDEE' ? '/' : portal[session.user.role], { replace: true })
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    setError('')
    const form = new FormData(event.currentTarget)
    const input = { email: String(form.get('email')), password: String(form.get('password')) }
    const result = register ? registerSchema.safeParse({ ...input, fullName: String(form.get('name')) }) : loginSchema.safeParse(input)
    if (!result.success) { setError(result.error.issues[0]?.message ?? 'Review the form and try again.'); return }
    setBusy(true)
    try {
      finish(register ? await authApi.register({ ...input, fullName: String(form.get('name')).trim() }) : await authApi.login(input))
    } catch (problem) { setError(problem instanceof Error ? problem.message : 'Sign-in failed.') }
    finally { setBusy(false) }
  }

  async function submitGoogle(token: string, password?: string) {
    setBusy(true)
    setError('')
    try { finish(await authApi.google(token, password)) }
    catch (problem) {
      if (problem instanceof ApiError && problem.status === 409 && problem.message.includes('existing account password') && !password) setGoogle(token)
      setError(problem instanceof Error ? problem.message : 'Google sign-in failed.')
    } finally { setBusy(false) }
  }
  return <AuthLayout title={register ? 'Create your account' : 'Sign in'}>
    <p>{register ? 'Find events and keep your tickets in one place.' : 'Sign in to manage bookings and access your tickets.'}</p>
    <form className="form-stack" onSubmit={submit}>
      {register && <FormField label="Full name"><Input autoComplete="name" name="name" maxLength={150} required /></FormField>}
      <FormField label="Email"><Input type="email" autoComplete="email" name="email" required /></FormField>
      <FormField label="Password" hint={register ? 'Use at least 12 characters.' : undefined}>
        <Input name="password" type="password" autoComplete={register ? 'new-password' : 'current-password'} required />
      </FormField>
      {error && <div className="error-box" role="alert">{error}</div>}
      <Button type="submit" disabled={busy}>{busy ? 'Please wait…' : register ? 'Create account' : 'Sign in'}</Button>
    </form>
    <GoogleSignInButton disabled={busy} onCredential={token => void submitGoogle(token)} onError={setError} />
    {google && <form className="form-stack" onSubmit={event => {
      event.preventDefault()
      void submitGoogle(google, String(new FormData(event.currentTarget).get('existingPassword')))
    }}>
      <FormField label="Confirm your existing account password"><Input name="existingPassword" type="password" autoComplete="current-password" required /></FormField>
      <Button type="submit" variant="secondary" disabled={busy}>Link Google account</Button>
    </form>}
    <p>{register ? 'Already have an account?' : 'New to aasana.lk?'} <Link className="text-link"
      to={register ? '/login' : '/register'} state={location.state}>{register ? 'Sign in' : 'Create an account'}</Link></p>
  </AuthLayout>
}
