import AxeBuilder from "@axe-core/playwright";
import { expect, type Page, test } from "@playwright/test";

async function signIn(page: Page, path = "/") {
  await page.goto(path);
  await page.getByLabel("User name").fill("staff");
  await page.getByLabel("Password").fill("console-staff-pw"); // of the throwaway stack
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("navigation", { name: "Main" })).toBeVisible();
}

async function expectAccessible(page: Page, what: string) {
  const { violations } = await new AxeBuilder({ page })
    .withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"])
    .analyze();
  expect(
    violations.map((v) => `${v.id}: ${v.nodes.map((n) => `${n.target} ${n.failureSummary}`).join("; ")}`),
    what,
  ).toEqual([]);
}

for (const colorScheme of ["light", "dark"] as const) {
  test(`every screen is accessible (${colorScheme})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme });
    await page.goto("/");
    await expect(page.getByRole("button", { name: "Sign in" })).toBeVisible();
    await expectAccessible(page, "sign in");
    await signIn(page);
    await expect(page.getByRole("link", { name: "order-104" })).toBeVisible();
    await expectAccessible(page, "payments");
    await page.getByRole("link", { name: "order-106" }).click();
    await expect(page.getByText("We will ask again by ourselves")).toBeVisible();
    await expectAccessible(page, "a waiting payment");
    await page.getByRole("link", { name: "Dead jobs" }).click();
    await expect(page.getByRole("heading", { name: "Dead jobs" })).toBeVisible();
    await expect(page.getByText("Updated").filter({ visible: true })).toBeVisible();
    await expectAccessible(page, "dead jobs");
  });
}

test("a wrong password says so and lets nobody in", async ({ page }) => {
  await page.goto("/");
  await page.getByLabel("User name").fill("staff");
  await page.getByLabel("Password").fill("wrong");
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByText("That user name or password is not right.")).toBeVisible();
  await expect(page.getByRole("navigation", { name: "Main" })).toHaveCount(0);
});

test("the timeline shows the time that nobody knew anything", async ({ page }) => {
  await signIn(page);
  await page.getByRole("link", { name: "order-104" }).click();
  await expect(page.getByText(/The bank did not answer. We asked again and had the answer after \d+ s/)).toBeVisible();
  await expect(page.locator(".unknown")).toHaveCount(1);
  await expect(page.getByRole("status").getByText("Money taken")).toBeVisible();
});

test("the filter is in the address, and back returns to it", async ({ page }) => {
  await signIn(page, "/?state=waiting");
  await expect(page.getByRole("link", { name: "order-106" })).toBeVisible();
  await expect(page.getByRole("link", { name: "order-101" })).toHaveCount(0);
  await page.keyboard.press("j");
  await expect(page.getByRole("link", { name: "order-106" })).toBeFocused();
  await page.keyboard.press("Enter");
  await expect(page.getByRole("heading", { name: "What happened" })).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(page).toHaveURL(/\?state=waiting$/);

  await page.getByRole("button", { name: "Key shortcuts on" }).click();
  await page.getByRole("link", { name: "Skip to content" }).focus();
  await page.keyboard.press("j");
  await expect(page.getByRole("link", { name: "Skip to content" })).toBeFocused();
});

test("old data stays on the screen and says that it is old", async ({ page }) => {
  await page.clock.install();
  await signIn(page);
  await expect(page.getByRole("link", { name: "order-101" })).toBeVisible();
  await page.route("**/admin/payments*", (route) => route.abort());
  await page.clock.runFor(20_000);
  await expect(page.getByText(/Could not refresh. Showing \d\d:\d\d:\d\d/)).toBeVisible();
  await expect(page.getByRole("link", { name: "order-101" })).toBeVisible();
});

test("if nothing can be loaded, a person can try again", async ({ page }) => {
  await signIn(page, "/dead-jobs");
  await page.route("**/admin/payments*", (route) => route.abort());
  await page.getByRole("link", { name: "Payments", exact: true }).click();
  await expect(page.getByText("The payments could not be loaded.")).toBeVisible();
  await page.unroute("**/admin/payments*");
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page.getByRole("link", { name: "order-101" })).toBeVisible();
});

test("nothing scrolls sideways on a phone", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 });
  await signIn(page);
  for (const name of ["order-106", "order-104"]) {
    await expect(page.getByRole("link", { name })).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(375);
    await page.getByRole("link", { name }).click();
    await expect(page.getByRole("heading", { name: "Background work" })).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(375);
    await page.keyboard.press("Escape");
  }
});

test("a laptop with a wrong clock still shows how long we wait", async ({ page }) => {
  await page.clock.install({ time: Date.now() + 5 * 3_600_000 });
  await signIn(page);
  await page.getByRole("link", { name: "order-106" }).click();
  await expect(page.getByText(/Waiting for the bank for (\d+ min )?\d+ s\./)).toBeVisible();
});

test("going back keeps the place, and j works on the next page too", async ({ page }) => {
  await signIn(page);
  await page.getByRole("link", { name: "order-104" }).focus();
  await page.keyboard.press("Enter");
  await expect(page.getByRole("heading", { name: "What happened" })).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(page.getByRole("link", { name: "order-104" })).toBeFocused();

  await page.getByRole("link", { name: "Dead jobs", exact: true }).click();
  const inTheTable = page.getByRole("table", { name: /Dead jobs/ }).getByRole("link", { name: "order-105" });
  await expect(inTheTable).toBeVisible();
  await page.keyboard.press("j");
  await expect(inTheTable).toBeFocused();
});

test("on a touch screen, links are big enough for a finger", async ({ browser }) => {
  const context = await browser.newContext({ hasTouch: true, isMobile: true, viewport: { width: 320, height: 640 } });
  const page = await context.newPage();
  await signIn(page);
  await page.getByRole("link", { name: "order-105" }).click();
  for (const name of ["Back to payments", "Go to dead jobs"]) {
    const box = await page.getByRole("link", { name }).boundingBox();
    expect(box?.height, name).toBeGreaterThanOrEqual(44);
  }
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(320);
  await context.close();
});

// Last, because it changes the data.
test("find a dead job, retry it, see it done", async ({ page }) => {
  await signIn(page);
  await page.getByRole("link", { name: /\d+ dead jobs?/ }).click();
  const row = page.getByRole("row").filter({ hasText: "order-105" });
  await expect(row).toContainText("Write the payment into the ledger");
  await row.getByRole("button", { name: /Retry/ }).click();
  await expect(page.getByText("Job queued again")).toBeVisible();
  await expect(row).toHaveCount(0);
  await expect(page.getByRole("heading", { name: "Dead jobs" })).toBeFocused();

  await page.getByRole("link", { name: "Payments", exact: true }).click();
  await page.getByRole("link", { name: "order-105" }).click();
  const job = page.getByRole("listitem").filter({ hasText: "Write the payment into the ledger" });
  await expect(job).toContainText(/Done \d\d:\d\d:\d\d/);
});
