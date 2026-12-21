import AxeBuilder from '@axe-core/playwright';
import type { Page } from '@playwright/test';
import { expect, mockApi, test } from './fixtures';

const WCAG_TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];

async function expectNoViolations(page: Page) {
  // Result cards fade in; checking contrast mid-fade reports false failures.
  await page.waitForFunction(() =>
    document
      .getAnimations()
      .filter((a) => a.effect?.getTiming().iterations !== Infinity)
      .every((a) => a.playState === 'finished'),
  );
  const results = await new AxeBuilder({ page }).withTags(WCAG_TAGS).analyze();
  const summary = results.violations.map((v) => `${v.id}: ${v.help} (${v.nodes.length} nodes)`);
  expect(summary, summary.join('\n')).toEqual([]);
}

test.describe('WCAG 2.1 AA checks with axe-core', () => {
  test('home page before a search', async ({ page }) => {
    await mockApi(page);
    await page.goto('/');
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await expectNoViolations(page);
  });

  test('results with one source timed out', async ({ page }) => {
    await mockApi(page);
    await page.goto('/?q=data+visualization');
    await expect(page.getByRole('heading', { name: /Results for/ })).toBeVisible();
    await expect(page.getByRole('status')).toContainText('2 results for data visualization.');
    await expect(page.getByRole('status')).toContainText('Open Library did not respond in time');
    await expectNoViolations(page);
  });

  test('results at phone width', async ({ page }) => {
    await page.setViewportSize({ width: 375, height: 800 });
    await mockApi(page);
    await page.goto('/?q=data+visualization');
    await expect(page.getByRole('heading', { name: /Results for/ })).toBeVisible();
    await expectNoViolations(page);
    const overflow = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth);
    expect(overflow, 'page scrolls horizontally at 375px').toBe(false);
  });

  test('record detail view', async ({ page }) => {
    await mockApi(page);
    await page.goto('/records/loc/00269187');
    const heading = page.getByRole('heading', { level: 1, name: 'Data visualization techniques' });
    await expect(heading).toBeFocused();
    await expectNoViolations(page);
  });

  test('error state', async ({ page }) => {
    await mockApi(page, { failSearch: true });
    await page.goto('/?q=maps');
    await expect(page.getByRole('heading', { name: 'The search did not complete' })).toBeVisible();
    await expect(page.getByText('The server is restarting.', { exact: true })).toBeVisible();
    await expectNoViolations(page);
  });
});

test.describe('keyboard use', () => {
  test('skip link is first and moves focus to the main content', async ({ page }) => {
    await mockApi(page);
    await page.goto('/');
    await page.keyboard.press('Tab');
    const skip = page.getByRole('link', { name: 'Skip to main content' });
    await expect(skip).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(page.locator('main')).toBeFocused();
  });

  test('a search can be run and a result opened without a mouse', async ({ page }) => {
    await mockApi(page);
    await page.goto('/');
    await page.getByRole('searchbox').focus();
    await page.keyboard.type('data visualization');
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\?q=data\+visualization/);
    const first = page.getByRole('link', { name: 'Data visualization techniques' });
    await first.focus();
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/records\/loc\/00269187$/);
    await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
    await page.getByRole('button', { name: 'Back to results' }).press('Enter');
    await expect(page).toHaveURL(/\?q=data\+visualization/);
  });

  test('focus is visible on interactive elements', async ({ page }) => {
    await mockApi(page);
    await page.goto('/');
    await page.getByRole('searchbox').focus();
    const outline = await page.getByRole('searchbox').evaluate((el) => getComputedStyle(el).outlineStyle);
    expect(outline).not.toBe('none');
  });
});
