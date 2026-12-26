import { expect, test, type Page } from "@playwright/test";
import { confirmPin, field, newCustomer, newOrder, newPhone, PIN, press, pressButton, register, text } from "./helpers";

const walletBalance = (page: Page) => page.getByLabel("Số dư ví", { exact: true }).filter({ visible: true });

async function fillWallet(page: Page, amount: string) {
  await pressButton(page, /Ví Lộc/);
  await pressButton(page, "Nạp ví");
  await field(page, "Số tiền nạp").fill(amount);
  await pressButton(page, `Nạp ${Number(amount).toLocaleString("vi-VN")}đ`);
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã nạp vào ví" })).toBeVisible();
  await pressButton(page, "Về ví");
}

test("moves money between the account, the wallet and a linked bank", async ({ page }) => {
  await register(page);
  await fillWallet(page, "1000000");
  await expect(walletBalance(page)).toHaveText("1.000.000đ");

  await pressButton(page, "Liên kết ngân hàng");
  await field(page, "Số tài khoản").fill("0071000277");
  await pressButton(page, "Nhận mã OTP");
  const hint = await text(page, /Mã của bạn là \d{6}/).innerText();
  await field(page, "Mã OTP do Vietcombank gửi").fill(/\d{6}/.exec(hint)![0]);
  await pressButton(page, "Liên kết");
  await expect(text(page, "0071 *** 277")).toBeVisible();

  await pressButton(page, "Rút về");
  await page.getByRole("radio", { name: "Vietcombank" }).click();
  await pressButton(page, "Rút 300.000đ");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã rút khỏi ví" })).toBeVisible({ timeout: 30_000 });
  await pressButton(page, "Về ví");
  await expect(walletBalance(page)).toHaveText("700.000đ");
});

test("sends money to the wallet of another customer", async ({ page }) => {
  const friend = await newCustomer("Lê Quốc Tuấn");
  await register(page);
  await fillWallet(page, "500000");
  await pressButton(page, /Chuyển sang ví khác/);
  await field(page, "Số điện thoại người nhận").fill(friend.phone);
  await expect(text(page, "Lê Quốc Tuấn, đang dùng Ví Lộc")).toBeVisible();
  await field(page, "Số tiền").fill("200000");
  await field(page, "Lời nhắn").fill("Tiền cà phê");
  await pressButton(page, "Chuyển 200.000đ");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã chuyển" })).toBeVisible();
  await pressButton(page, "Xem Ví Lộc");
  await expect(walletBalance(page)).toHaveText("300.000đ");
});

test("pays a bill with a voucher and lets the next one pay itself", async ({ page }) => {
  await register(page);
  await fillWallet(page, "2000000");
  await pressButton(page, "Hoá đơn");
  await pressButton(page, /^Điện$/);
  await field(page, "Mã khách hàng").fill(`pe${newPhone().slice(5)}77`);
  await pressButton(page, "Tìm hoá đơn");
  await expect(text(page, /Giảm 10\.000đ cho hoá đơn từ 100\.000đ/)).toBeVisible();

  await pressButton(page, /Tự trả hoá đơn này/);
  await pressButton(page, "Bật tự trả");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã bật tự trả" })).toBeVisible();
  await pressButton(page, "Tắt tự trả");
  await expect(page.getByRole("button", { name: "Bật tự trả" })).toBeVisible();
  await pressButton(page, "Quay lại");

  await pressButton(page, /^Trả \d/);
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã trả tiền điện" })).toBeVisible({ timeout: 30_000 });
  await expect(text(page, "−10.000đ")).toBeVisible();
  await pressButton(page, "Xong");
  await expect(text(page, "Không còn hoá đơn nào")).toBeVisible();
});

test("tops up a phone for less from the account", async ({ page }) => {
  await register(page);
  await pressButton(page, "Nạp ĐT");
  await field(page, "Số điện thoại").fill("0912345677");
  await expect(text(page, "VinaPhone, trả trước")).toBeVisible();
  await page.getByRole("radio", { name: "50.000đ", exact: true }).click();
  await expect(page.getByLabel("Cần trả")).toHaveText("48.500đ");
  await pressButton(page, "Nạp 50.000đ");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã nạp 50.000đ" })).toBeVisible({ timeout: 30_000 });
  await pressButton(page, "Về trang chủ");
  await expect(page.getByLabel("Số dư khả dụng")).toHaveText("9.951.500đ");
});

test("tops the wallet up on the way to paying a shop and earns cashback", async ({ page }) => {
  const order = await newOrder("Cà phê Gác Xép", 59_000);
  await register(page);
  await page.goto(`/pay/${order}`);
  await press(page, PIN);
  await pressButton(page, "Nạp thêm 59.000đ vào ví");
  await pressButton(page, "Nạp 59.000đ");
  await confirmPin(page);
  await pressButton(page, "Quay lại thanh toán");
  await pressButton(page, /Chọn mã giảm giá/);
  await page.getByRole("radio", { name: "Hoàn 10%" }).click();
  await pressButton(page, "Xong");
  await pressButton(page, "Thanh toán 59.000đ");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã thanh toán" })).toBeVisible({ timeout: 30_000 });
  await expect(text(page, "Ví Lộc", { exact: true })).toBeVisible();
  await pressButton(page, "Về trang chủ");
  await pressButton(page, /^Tất cả$/);
  await pressButton(page, "Ưu đãi");
  await expect(page.getByLabel("Tiền hoàn tháng này")).toHaveText("5.900đ");
});
