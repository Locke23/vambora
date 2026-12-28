import { defineConfig } from '@playwright/test';
export default defineConfig({
  testDir: 'tests', forbidOnly: !!process.env.CI, retries: process.env.CI ? 1 : 0,
  webServer: { command: 'node tests/server.mjs', url: 'http://127.0.0.1:4173', reuseExistingServer: !process.env.CI },
  use: { baseURL: 'http://127.0.0.1:4173', viewport: { width: 390, height: 844 }, timezoneId: 'America/Sao_Paulo', locale: 'pt-BR', screenshot: 'only-on-failure',
    launchOptions: process.env.CHROME ? { executablePath: process.env.CHROME } : {} },
});
