import { GoogleOAuthProvider } from '@react-oauth/google'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { useEffect, type ReactNode } from 'react'
import { Toaster } from 'sonner'
import { useAuthStore } from '../store/useAuthStore'
import { useSeatSelectionStore } from '../store/useSeatSelectionStore'
import { ApiError } from '../types/problemDetail.types'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: { staleTime: 15_000, retry: (attempt, error) => attempt < 1 && (!(error instanceof ApiError) || !error.status || error.status >= 500) },
    mutations: { retry: false },
  },
})
export function Providers({ children }: { children: ReactNode }) {
  useEffect(() => useAuthStore.subscribe((next, previous) => {
    if (previous.session && previous.session.user.id !== next.session?.user.id) {
      queryClient.clear()
      useSeatSelectionStore.getState().reset()
    }
  }), [])
  const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID?.trim()
  const app = <QueryClientProvider client={queryClient}>{children}<Toaster richColors position="bottom-right" /></QueryClientProvider>
  return clientId ? <GoogleOAuthProvider clientId={clientId}>{app}</GoogleOAuthProvider> : app
}
