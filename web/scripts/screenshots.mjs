// Captures README screenshots from a running shelfmark instance (default http://localhost:8081).
// Usage: npm run screenshots [-- http://host:port]
// The query and record below assume the sample OAKTrust index described in the README.
import { mkdir } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from '@playwright/test';

const base = process.argv[2] ?? 'http://localhost:8081';
const outDir = resolve(dirname(fileURLToPath(import.meta.url)), '../../docs/screenshots');
const query = 'Galveston Bay';
const harvestedRecordTitle = /Galveston Bay oyster maps/;

async function waitForResults(page) {
  await page.getByRole('heading', { name: /Results for|No matches/ }).waitFor({ timeout: 20_000 });
}

// Scrolls the results heading to the top so the first few cards, including the first
// harvested OAKTrust record, are in view.
async function scrollToResults(page) {
  await page.evaluate(() => {
    const heading = document.getElementById('results-title');
    if (heading) window.scrollTo(0, heading.getBoundingClientRect().top + window.scrollY - 16);
  });
}

await mkdir(outDir, { recursive: true });
const browser = await chromium.launch();
try {
  const desktop = await browser.newPage({ viewport: { width: 1280, height: 900 }, reducedMotion: 'reduce' });
  await desktop.goto(`${base}/?q=${encodeURIComponent(query)}`);
  await waitForResults(desktop);
  await scrollToResults(desktop);
  await desktop.screenshot({ path: `${outDir}/results.png` });

  const harvestedRecord = desktop.locator('.result__title a[href^="/records/local/"]', { hasText: harvestedRecordTitle });
  await harvestedRecord.click();
  await desktop.locator('.record__fields').waitFor({ timeout: 20_000 });
  await desktop.evaluate(() => window.scrollTo(0, 0));
  await desktop.screenshot({ path: `${outDir}/record.png` });

  const phone = await browser.newPage({
    viewport: { width: 390, height: 844 },
    deviceScaleFactor: 2,
    reducedMotion: 'reduce',
  });
  await phone.goto(`${base}/?q=${encodeURIComponent(query)}`);
  await waitForResults(phone);
  await scrollToResults(phone);
  await phone.screenshot({ path: `${outDir}/phone.png` });
  console.log(`Saved screenshots to ${outDir}`);
} finally {
  await browser.close();
}
