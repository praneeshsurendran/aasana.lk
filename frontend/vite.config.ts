import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv, type ProxyOptions } from 'vite'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), 'DEV_')
  const targets = [
    ['^/api/events/[^/]+/seats', env.DEV_INVENTORY_URL],
    ['^/api/seats(?:[/?]|$)', env.DEV_INVENTORY_URL],
    ['^/api/(?:events|venues)(?:[/?]|$)', env.DEV_CATALOG_URL],
    ['^/api/bookings(?:[/?]|$)', env.DEV_BOOKING_URL],
    ['^/api/(?:tickets|audit)(?:[/?]|$)', env.DEV_TICKET_URL],
    ['^/api/(?:auth|users|admin)(?:[/?]|$)', env.DEV_AUTH_URL],
    ['^/(?:actuator|\\.well-known)(?:[/?]|$)', env.DEV_AUTH_URL],
  ] as const
  const proxy: Record<string, ProxyOptions> = {}
  for (const [route, target] of targets) {
    if (target) proxy[route] = { target, changeOrigin: true }
  }
  return {
    plugins: [react(), tailwindcss()],
    server: { proxy },
  }
})
