import { expect, test } from "@playwright/test";
import { newOrder, newShop, openApp, PIN, register } from "./helpers";

let shop: string;
test.describe.configure({ mode: "serial" });
test.beforeAll(async () => {
  shop = await newShop("Gốm Bát Nhỏ");
});

test("pays an order by QR code", async ({ page }) => {
  await page.goto(await newOrder(shop, 630000));
  await expect(page.getByRole("heading", { name: "630.000đ" })).toBeVisible();
  await page.getByRole("button", { name: "Tạo mã QR" }).click();
  await expect(page.getByRole("heading", { name: "Đã nhận 630.000đ" })).toBeVisible({ timeout: 30_000 });
  await expect(page.getByRole("link", { name: "Về cửa hàng" })).toHaveAttribute("href", "https://shop.example/orders");
});

test("offers another way after the bank refused", async ({ page }) => {
  await page.goto(await newOrder(shop, 500001));
  await page.getByRole("button", { name: "Tạo mã QR" }).click();
  await expect(page.getByText("Thanh toán không thành công")).toBeVisible({ timeout: 30_000 });
  await page.getByRole("button", { name: "Chọn cách trả khác" }).click();
  await expect(page.getByRole("heading", { name: "Chọn cách thanh toán" })).toBeVisible();
});

test("pays from a Lộc account after the login", async ({ page }) => {
  const order = await newOrder(shop, 250000);
  const phone = await register(page);
  await page.context().clearCookies();
  await page.goto(order);
  await page.getByRole("radio", { name: /Tài khoản Lộc/ }).check();
  await page.getByRole("link", { name: "Đăng nhập để trả" }).click();
  await page.getByLabel("Số điện thoại").fill(phone);
  await page.getByLabel("Mã PIN 6 số").fill(PIN);
  await page.getByRole("button", { name: "Đăng nhập", exact: true }).click();
  await page.getByRole("radio", { name: /Tài khoản Lộc/ }).check();
  await page.getByRole("button", { name: "Trả 250.000đ" }).click();
  await expect(page.getByRole("heading", { name: "Mở app Lộc để duyệt" })).toBeVisible();
  await (await openApp(phone)).approve();
  await expect(page.getByRole("heading", { name: "Đã nhận 250.000đ" })).toBeVisible();

  // The report is built from events, so it can come a moment later.
  await expect(async () => {
    await page.goto("/spending");
    await expect(page.getByText("Gốm Bát Nhỏ")).toBeVisible({ timeout: 2000 });
  }).toPass({ timeout: 30_000 });
});

test("buys on credit after a yes on the phone", async ({ page }) => {
  const order = await newOrder(shop, 630_000);
  const phone = await register(page);
  const app = await openApp(phone);
  await app.usePayLater();
  await page.goto(order);
  await page.getByRole("radio", { name: /Trả sau với Lộc/ }).check();
  await expect(page.getByRole("radio", { name: /3 kỳ, mỗi kỳ 216.300đ/ })).toBeChecked();
  await page.getByRole("button", { name: "Xác nhận trong app Lộc" }).click();
  await expect(page.getByRole("heading", { name: "Mở app Lộc để duyệt" })).toBeVisible();
  await app.approve();
  await expect(page.getByRole("heading", { name: "Đã mua bằng Trả sau" })).toBeVisible();
  await expect(page.getByText("Trả sau, 3 kỳ, tổng 648.900đ")).toBeVisible();
});

test("says so when the link is wrong", async ({ page }) => {
  await page.goto("/pay/nothing");
  await expect(page.getByText("Không có yêu cầu thanh toán này")).toBeVisible();
});
