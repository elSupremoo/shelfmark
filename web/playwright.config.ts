import { defineConfig, devices } from '@playwright/test';

// The accessibility suite runs against the production build served by `vite preview`, with the
// API answered from fixtures, so it needs neither the Spring Boot app nor the network.
export default defineConfig({
  testDir: './e2e',
  testMatch: '**/*.spec.ts',
  fullyParallel: true,
  reporter: [['list']],
  use: {
    baseURL: 'http://localhost:4181',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: {
    command: 'npx vite preview --port 4181 --strictPort',
    url: 'http://localhost:4181',
    reuseExistingServer: false,
    timeout: 60_000,
  },
});
