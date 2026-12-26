import { expect, test } from "@playwright/test";
import { newOrder, PIN, press, pressButton, register, signInElsewhere, text } from "./helpers";

test("remembers the customer and asks only for the PIN", async ({ page }) => {
  await register(page, { deposit: false });
  await page.getByRole("tab", { name: "Tài khoản" }).click();
  await pressButton(page, "Khoá app");
  await expect(page.getByRole("heading", { name: "Chào Hà" })).toBeVisible();
  await press(page, "111111");
  await expect(text(page, "Mã PIN chưa đúng.")).toBeVisible();
  await press(page, PIN);
  await expect(page.getByLabel("Số dư khả dụng")).toHaveText("0đ");
});

test("loads everything again when it is locked and opened at once", async ({ page }) => {
  await register(page, { deposit: false });
  await expect(page.getByLabel("Số dư khả dụng")).toHaveText("0đ");
  await page.getByRole("tab", { name: "Tài khoản" }).click();
  await pressButton(page, "Khoá app");
  await press(page, PIN);
  await expect(page.getByLabel("Số dư khả dụng")).toHaveText("0đ");
});

test("locks after five minutes without a touch", async ({ page }) => {
  await page.clock.install();
  await register(page, { deposit: false });
  await page.clock.fastForward("06:00");
  await expect(text(page, "Bạn không dùng app trong 5 phút")).toBeVisible();
  await expect(page.getByLabel("Số dư khả dụng")).toBeHidden();
});

test("signs another device out and changes the PIN", async ({ page }) => {
  const phone = await register(page, { deposit: false });
  await signInElsewhere(phone, "Galaxy S24");
  await page.getByRole("tab", { name: "Tài khoản" }).click();
  await pressButton(page, /Trung tâm bảo mật/);
  await pressButton(page, /Thiết bị đăng nhập/);
  await expect(text(page, "Galaxy S24")).toBeVisible();
  await expect(text(page, "Máy này")).toBeVisible();
  await page.getByRole("button", { name: "Đăng xuất", exact: true }).click();
  await expect(text(page, "Galaxy S24")).toBeHidden();

  await pressButton(page, "Quay lại");
  await pressButton(page, /Đổi mã PIN/);
  await press(page, PIN);
  await expect(page.getByRole("heading", { name: "Mã PIN mới" })).toBeVisible();
  await press(page, "135790");
  await expect(page.getByRole("heading", { name: "Nhập lại mã PIN mới" })).toBeVisible();
  await press(page, "135790");
  await expect(text(page, "Đã đổi mã PIN")).toBeVisible();
  await pressButton(page, "Xong");
  await pressButton(page, "Đăng xuất khỏi máy này");
  await pressButton(page, "Đăng nhập");
  await expect(page.getByRole("heading", { name: "Số điện thoại của bạn" })).toBeVisible();
  await press(page, phone);
  await pressButton(page, "Tiếp tục");
  await expect(page.getByRole("heading", { name: "Nhập mã PIN" })).toBeVisible();
  await press(page, "135790");
  await expect(page.getByRole("heading", { name: "Chào Hà" })).toBeVisible();
});

test("opens the link of an order after the sign-in and pays it", async ({ page }) => {
  const order = await newOrder("Gốm Bát Nhỏ", 250_000);
  await register(page);
  await page.goto(`/pay/${order}`);
  await expect(page.getByRole("heading", { name: "Chào Hà" })).toBeVisible();
  await press(page, PIN);
  await expect(text(page, "Bát ăn cơm men lam, 4 cái")).toBeVisible();
  await expect(text(page, /Ví Lộc còn 0đ, thiếu 250\.000đ/)).toBeVisible();
  await pressButton(page, "Trả bằng Tài khoản Lộc");
  await press(page, PIN);
  await expect(page.getByRole("heading", { name: "Đã thanh toán" })).toBeVisible({ timeout: 30_000 });
  await pressButton(page, "Về trang chủ");
  await expect(page.getByLabel("Số dư khả dụng")).toHaveText("9.750.000đ");
});
