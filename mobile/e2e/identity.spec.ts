import { expect, test } from "@playwright/test";
import { field, newPhone, PIN, press, pressButton, register, text, typeCode, useSampleCard } from "./helpers";

async function toPhotos(page: import("@playwright/test").Page) {
  const phone = newPhone();
  await page.goto("/register");
  await press(page, phone);
  await pressButton(page, "Nhận mã OTP");
  await typeCode(page);
  return phone;
}

test("says how many tries are left after a wrong code", async ({ page }) => {
  await page.goto("/register");
  await press(page, newPhone());
  await pressButton(page, "Nhận mã OTP");
  const code = /\d{6}/.exec(await text(page, /Mã của bạn là/).innerText())![0];
  await press(page, String((Number(code) + 1) % 10 ** 6).padStart(6, "0"));
  await pressButton(page, "Xác nhận");
  await expect(text(page, /bạn còn 2 lần thử/)).toBeVisible();
  await press(page, code);
  await pressButton(page, "Xác nhận");
  await expect(page.getByRole("heading", { name: "Chụp mặt trước CCCD" })).toBeVisible();
});

test("asks for new photos, then waits for an employee", async ({ page }) => {
  await toPhotos(page);
  await useSampleCard(page, "Ảnh bị loá");
  await expect(page.getByRole("heading", { name: "Ảnh CCCD bị loá" })).toBeVisible();
  await pressButton(page, "Chụp lại CCCD");
  await useSampleCard(page, "Khuôn mặt khớp 82%");
  await expect(page.getByRole("heading", { name: "Lộc cần xem lại hồ sơ của bạn" })).toBeVisible();
  await pressButton(page, "Duyệt ngay (bản thử)");
  await expect(text(page, "TRẦN THU HÀ")).toBeVisible();
});

test("sets a new PIN after a face scan", async ({ page }) => {
  const phone = await register(page, { deposit: false });
  await page.reload();
  await pressButton(page, "Quên mã PIN?");
  await pressButton(page, "Bắt đầu xác minh");
  await typeCode(page);
  await pressButton(page, /dùng ảnh mẫu/);
  await expect(page.getByRole("heading", { name: "Đặt mã PIN mới" })).toBeVisible();
  await press(page, "140398");
  await expect(page.getByRole("heading", { name: "Nhập lại mã PIN mới" })).toBeVisible();
  await press(page, "140398");
  await expect(text(page, /Mã PIN này dễ đoán/)).toBeVisible();
  await press(page, "975310");
  await expect(page.getByRole("heading", { name: "Nhập lại mã PIN mới" })).toBeVisible();
  await press(page, "975310");
  await expect(text(page, "Đã đổi mã PIN")).toBeVisible();
  await pressButton(page, "Đăng nhập");
  await expect(text(page, new RegExp(phone.slice(-3)))).toBeVisible();
  await press(page, PIN);
  await expect(text(page, /Mã PIN chưa đúng/)).toBeVisible();
  await press(page, "975310");
  await expect(page.getByRole("heading", { name: "Chào Hà" })).toBeVisible();
});

test("shows the profile and changes the contact", async ({ page }) => {
  await register(page, { deposit: false });
  await page.getByRole("tab", { name: "Tài khoản" }).click();
  await pressButton(page, /Thông tin cá nhân/);
  await expect(text(page, "Đã xong")).toBeVisible();
  await expect(text(page, "14/03/1998")).toBeVisible();
  await pressButton(page, "Sửa email và địa chỉ");
  await field(page, "Email").fill("thuha@mail.example");
  await pressButton(page, "Lưu");
  await expect(text(page, "thuha@mail.example")).toBeVisible();
});
