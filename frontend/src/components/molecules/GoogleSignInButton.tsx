import { GoogleLogin } from '@react-oauth/google'

export function GoogleSignInButton({ onCredential, onError, disabled }: {
  onCredential: (token: string) => void; onError: (message: string) => void; disabled?: boolean
}) {
  if (!import.meta.env.VITE_GOOGLE_CLIENT_ID?.trim()) return null
  return <div aria-busy={disabled} className={disabled ? 'pointer-events-none opacity-60' : undefined}>
    <GoogleLogin text="continue_with" shape="rectangular" onSuccess={({ credential }) => {
      if (credential && !disabled) onCredential(credential)
      else if (!credential) onError('Google did not return a credential. Try again.')
    }} onError={() => onError('Google sign-in did not complete. Try again.')} />
  </div>
}
