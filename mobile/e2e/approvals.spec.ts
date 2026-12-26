import { expect, test } from "@playwright/test";
import { askToSignIn, confirmPin, field, newCustomer, press, pressButton, register, signInElsewhere, text, website } from "./helpers";

test("saves a recipient and sends money to them", async ({ page }) => {
  await register(page);
  await page.getByRole("tab", { name: "Tài khoản" }).click();
  await pressButton(page, /Người nhận đã lưu/);
  await pressButton(page, "Thêm người nhận");
  await page.getByRole("radio", { name: "BIDV" }).click();
  await field(page, "Số tài khoản").fill("12410006735");
  await expect(text(page, "VU NGOC MAI").or(text(page, "Tên do ngân hàng trả về")).first()).toBeVisible();
  await field(page, "Tên gợi nhớ (không bắt buộc)").fill("Mai kế toán");
  await pressButton(page, "Lưu người nhận");
  await confirmPin(page);
  await expect(text(page, /đã xác thực PIN/)).toBeVisible();
  await pressButton(page, "Chuyển tiền");
  await press(page, "50000");
  await page.getByRole("button", { name: "Tiếp tục" }).last().click();
  await pressButton(page, "Chuyển 50.000đ");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã chuyển tiền" })).toBeVisible({ timeout: 40_000 });
});

test("approves what the website prepared", async ({ page }) => {
  const friend = await newCustomer("Lê Quốc Tuấn");
  const web = await website(await register(page));
  const order = await web.transfer(friend.phone, "LE QUOC TUAN", 1_500_000);
  await expect(page.getByRole("heading", { name: "Duyệt lệnh chuyển?" })).toBeVisible({ timeout: 15_000 });
  await expect(text(page, "1.500.000đ")).toBeVisible();
  await pressButton(page, "Đúng, nhập mã PIN");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã duyệt lệnh chuyển" })).toBeVisible();
  expect((await web.order(order.id)).status).toBe("APPROVED");
  await pressButton(page, "Xong");
  await expect(page.getByLabel("Số dư khả dụng")).toHaveText("8.500.000đ");

  const second = await web.transfer(friend.phone, "LE QUOC TUAN", 90_000);
  await expect(page.getByRole("heading", { name: "Duyệt lệnh chuyển?" })).toBeVisible({ timeout: 15_000 });
  await pressButton(page, "Từ chối");
  await expect(page.getByRole("heading", { name: "Lệnh đã huỷ" })).toBeVisible();
  expect((await web.order(second.id)).status).toBe("DECLINED");
});

test("lets a browser in", async ({ page }) => {
  const phone = await register(page, { deposit: false });
  await askToSignIn(phone);
  await expect(page.getByRole("heading", { name: "Đăng nhập trên web?" })).toBeVisible({ timeout: 15_000 });
  await expect(text(page, "Chrome trên Mac")).toBeVisible();
  await pressButton(page, "Đúng là tôi, đăng nhập");
  await expect(page.getByRole("heading", { name: "Đã đăng nhập trên web" })).toBeVisible();
});

test("locks a strange device out and asks for a new PIN", async ({ page }) => {
  const phone = await register(page, { deposit: false });
  await signInElsewhere(phone, "Samsung Galaxy A54");
  await page.reload();
  await press(page, "246810");
  await pressButton(page, /^Thông báo/);
  await pressButton(page, /Đăng nhập từ thiết bị lạ/);
  await expect(page.getByRole("heading", { name: "Có phải bạn vừa đăng nhập?" })).toBeVisible();
  await pressButton(page, "Không phải tôi, khoá ngay");
  await expect(page.getByRole("heading", { name: "Đã chặn thiết bị lạ" })).toBeVisible();
  await expect(signInElsewhere(phone, "Samsung Galaxy A54")).rejects.toThrow("pin_exposed");
  await pressButton(page, "Đổi mã PIN ngay");
  await expect(page.getByRole("heading", { name: "Nhập mã PIN hiện tại" })).toBeVisible();
});

test("switches a kind of news off", async ({ page }) => {
  await register(page, { deposit: false });
  await pressButton(page, /^Thông báo/);
  await pressButton(page, "Cài đặt thông báo");
  const offers = page.getByRole("switch", { name: "Ưu đãi" });
  await expect(offers).toBeChecked();
  await offers.click();
  await expect(offers).not.toBeChecked();
});
