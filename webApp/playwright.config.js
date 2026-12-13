const { defineConfig, devices } = require('@playwright/test');

module.exports = defineConfig({
  testDir: './tests',
  outputDir: '../build/browser-tests',
  reporter: 'list',
  use: { baseURL: 'http://127.0.0.1:8087', trace: 'retain-on-failure' },
  webServer: {
    command: 'python3 -m http.server 8087 --bind 127.0.0.1 --directory ../build/web',
    url: 'http://127.0.0.1:8087',
    reuseExistingServer: false,
    stdout: 'ignore',
    stderr: 'ignore',
  },
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] } },
    { name: 'firefox', use: { ...devices['Desktop Firefox'] } },
    { name: 'webkit-tablet', use: { ...devices['iPad Pro 11'] } },
  ],
});
