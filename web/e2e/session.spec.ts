import { expect, test } from "@playwright/test";
import { newPhone, openApp, PIN, register } from "./helpers";

test("asks for a login and returns to the page that was wanted", async ({ page }) => {
  const phone = await register(page, { deposit: false });
  await page.getByRole("button", { name: "Đăng xuất" }).click();
  await expect(page).toHaveURL(/\/login$/);
  await page.goto("/cards");
  await expect(page).toHaveURL(/\/login\?next=%2Fcards/);

  await page.getByLabel("Số điện thoại").fill(phone);
  await page.getByLabel("Mã PIN 6 số").fill("000000");
  await page.getByRole("button", { name: "Đăng nhập", exact: true }).click();
  await expect(page.getByText("Mã PIN chưa đúng")).toBeVisible();
  await page.getByLabel("Mã PIN 6 số").fill(PIN);
  await page.getByRole("button", { name: "Đăng nhập", exact: true }).click();
  await expect(page).toHaveURL(/\/cards$/);
});

test("keeps the tokens away from scripts and refuses other sites", async ({ page, request }) => {
  await register(page, { deposit: false });
  expect(await page.evaluate(() => document.cookie)).toBe("");
  const cookies = (await page.context().cookies()).filter((c) => c.name.startsWith("loc_"));
  expect(cookies.map((c) => [c.httpOnly, c.sameSite])).toEqual([[true, "Lax"], [true, "Lax"]]);

  const deposit = (origin?: string) => page.request.post("/api/bank/demo/deposits", { data: { amount: 1000 }, headers: origin ? { origin } : {} });
  expect((await deposit("https://evil.example")).status()).toBe(403);
  expect((await deposit()).status()).toBe(403);
  expect((await page.request.get("/api/bank/staff/users")).status()).toBe(404);
  expect((await request.get("/api/bank/accounts/me")).status()).toBe(401);
});

test("renews the session once when many requests need it at the same time", async ({ page }) => {
  await register(page);
  await page.context().clearCookies({ name: "loc_access" });
  const statuses = await page.evaluate(() => Promise.all(
    ["accounts/me", "cards", "savings", "jars", "transfers", "disputes"].map(async (path) => (await fetch(`/api/bank/${path}`)).status)));
  expect(statuses).toEqual([200, 200, 200, 200, 200, 200]);
  await page.context().clearCookies({ name: "loc_access" });
  await page.reload();
  await expect(page.getByRole("heading", { name: "Chào Hà" })).toBeVisible();
});

test("leaves for the login page when the session was ended", async ({ page, baseURL }) => {
  await page.context().addCookies([{ name: "loc_refresh", value: `gone-${newPhone()}`, url: baseURL! }]);
  await page.goto("/overview");
  await expect(page.getByText("Đăng nhập lại để tiếp tục")).toBeVisible();
});

test("lets a customer in who says yes on the phone", async ({ page }) => {
  const phone = await register(page, { deposit: false });
  const app = await openApp(phone);
  await page.context().clearCookies();
  await page.goto("/login");
  await page.getByRole("button", { name: "Duyệt trên điện thoại" }).click();
  await page.getByLabel("Số điện thoại").fill(phone);
  await page.getByRole("button", { name: "Gửi yêu cầu" }).click();
  await expect(page.getByRole("button", { name: "Gửi lại yêu cầu" })).toBeVisible();
  await app.letBrowserIn();
  await expect(page.getByRole("heading", { name: "Chào Hà" })).toBeVisible();

  await page.context().clearCookies();
  await page.goto("/login");
  const asked = page.waitForResponse("**/api/session/request");
  await page.getByRole("button", { name: "Đăng nhập bằng mã QR" }).click();
  const { id } = await (await asked).json();
  await expect(page.getByRole("img", { name: "Mã QR đăng nhập" })).toBeVisible();
  await app.letBrowserIn(id);
  await expect(page.getByRole("heading", { name: "Chào Hà" })).toBeVisible();
});

test("signs a strange device out", async ({ page }) => {
  await openApp(await register(page, { deposit: false }));
  await page.getByRole("link", { name: /^Thông báo/ }).click();
  await page.getByRole("link", { name: "Đăng nhập từ thiết bị lạ" }).click();
  await page.getByRole("button", { name: "Đăng xuất máy lạ" }).click();
  await expect(page.getByText("Đã chặn")).toBeVisible();
  await expect(page.getByRole("table").first().getByRole("row")).toHaveCount(2);
});

test("leaves after five minutes without use", async ({ page }) => {
  await page.clock.install();
  await register(page, { deposit: false });
  await page.clock.runFor("05:30");
  await expect(page).toHaveURL(/\/login\?ended=1/);
});
