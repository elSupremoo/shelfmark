import { existsSync } from 'node:fs';
import { chromium, test as base, type Page } from '@playwright/test';

export const searchResponse = {
  query: 'data visualization',
  page: 1,
  pageSize: 10,
  results: [
    {
      title: 'Data visualization techniques',
      authors: ['Bajaj, Chandrajit'],
      publisher: 'Wiley',
      year: 1999,
      isbns: ['9780471963561'],
      subjects: ['Database management', 'Computer graphics', 'Information visualization'],
      callNumber: 'QA76.9.D3 D155916 1999',
      format: 'Book',
      description: null,
      holdings: [
        {
          source: 'loc',
          sourceLabel: 'Library of Congress',
          id: '00269187',
          url: 'https://lccn.loc.gov/00269187',
          path: '/api/records/loc/00269187',
        },
      ],
    },
    {
      title: 'The Pepper Wreck : a Portuguese Indiaman at the mouth of the Tagus River',
      authors: ['Castro, Filipe Vieira de'],
      publisher: null,
      year: 2001,
      isbns: [],
      subjects: ['Major anthropology'],
      callNumber: null,
      format: 'Thesis',
      description: null,
      holdings: [{ source: 'local', sourceLabel: 'OAKTrust (harvested)', id: '1', url: null, path: '/api/records/local/1' }],
    },
  ],
  sources: [
    { source: 'loc', label: 'Library of Congress', state: 'ok', returned: 1, total: 425, elapsedMillis: 900, message: null },
    {
      source: 'openlibrary',
      label: 'Open Library',
      state: 'timeout',
      returned: 0,
      total: null,
      elapsedMillis: 6000,
      message: 'Open Library did not respond in time',
    },
    { source: 'local', label: 'OAKTrust (harvested)', state: 'ok', returned: 1, total: 1, elapsedMillis: 4, message: null },
  ],
};

export const recordResponse = {
  source: 'loc',
  sourceLabel: 'Library of Congress',
  id: '00269187',
  title: 'Data visualization techniques',
  authors: ['Bajaj, Chandrajit'],
  publisher: 'Wiley',
  year: 1999,
  isbns: ['0471963569', '9780471963561'],
  subjects: ['Database management', 'Computer graphics', 'Information visualization'],
  callNumber: 'QA76.9.D3 D155916 1999',
  format: 'Book',
  description: null,
  url: 'https://lccn.loc.gov/00269187',
};

export async function mockApi(page: Page, options: { failSearch?: boolean } = {}) {
  await page.route('**/api/search?**', (route) =>
    options.failSearch
      ? route.fulfill({
          status: 503,
          contentType: 'application/problem+json',
          body: JSON.stringify({ status: 503, title: 'Service Unavailable', detail: 'The server is restarting.' }),
        })
      : route.fulfill({ contentType: 'application/json', body: JSON.stringify(searchResponse) }),
  );
  await page.route('**/api/records/**', (route) =>
    route.fulfill({ contentType: 'application/json', body: JSON.stringify(recordResponse) }),
  );
}

/** Skips with a clear message instead of failing when the browser binary is missing. */
export const test = base.extend<{ browserCheck: void }>({
  browserCheck: [
    async ({}, use, testInfo) => {
      if (!existsSync(chromium.executablePath())) {
        testInfo.skip(true, 'Chromium is not installed. Run "npx playwright install chromium" to enable this suite.');
      }
      await use();
    },
    { auto: true },
  ],
});

export { expect } from '@playwright/test';
