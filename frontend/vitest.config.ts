import { defineConfig } from 'vitest/config'

const dom = {
  environment: 'jsdom',
  setupFiles: ['./tests/setup/dom.ts'],
}

export default defineConfig({
  test: {
    projects: [
      { test: { name: 'unit', environment: 'node', include: ['tests/unit/**/*.test.ts'] } },
      { test: { ...dom, name: 'components', include: ['tests/components/**/*.test.tsx'] } },
      { test: { ...dom, name: 'integration', include: ['tests/integration/**/*.test.{ts,tsx}'] } },
    ],
  },
})
