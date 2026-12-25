import { expect, test } from "@playwright/test";
import { confirmPin, field, PIN, press, pressButton, register, text } from "./helpers";

test("opens a card, shows its number for a while and limits it", async ({ page }) => {
  await register(page);
  await page.getByRole("button", { name: "Thẻ", exact: true }).click();
  await pressButton(page, "Mở thẻ");
  await confirmPin(page);
  await expect(page.getByLabel("Số thẻ", { exact: true })).toHaveText(/^•••• •••• •••• \d{4}$/);
  await pressButton(page, /Xem số thẻ/);
  await confirmPin(page);
  await expect(page.getByLabel("Số thẻ", { exact: true })).toHaveText(/^\d{4} \d{4} \d{4} \d{4}$/);
  await pressButton(page, /Ẩn số thẻ/);
  await expect(page.getByLabel("Số thẻ", { exact: true })).toHaveText(/^••••/);

  await page.getByRole("switch", { name: "Đóng băng thẻ" }).click();
  await expect(text(page, "Đang đóng băng, không trả được ở đâu")).toBeVisible();
  await page.getByRole("switch", { name: "Đóng băng thẻ" }).click();
  await expect(text(page, "Đang đóng băng, không trả được ở đâu")).toBeHidden();

  await pressButton(page, /Hạn mức mỗi ngày/);
  await field(page, "Hạn mức: Trả trên mạng").fill("90000000");
  await pressButton(page, "Lưu hạn mức");
  await expect(text(page, "Tăng hạn mức", { exact: true })).toBeVisible();
  await confirmPin(page);
  await pressButton(page, /Lịch sử thẻ/);
  await expect(text(page, /Trả trên mạng: .* thành 90\.000\.000đ/)).toBeVisible();
});

test("replaces a lost card", async ({ page }) => {
  await register(page);
  await page.getByRole("button", { name: "Thẻ", exact: true }).click();
  await pressButton(page, "Mở thẻ");
  await confirmPin(page);
  const before = await page.getByLabel("Số thẻ", { exact: true }).textContent();
  await pressButton(page, /Mất thẻ hoặc không dùng nữa/);
  await pressButton(page, "Khoá thẻ vĩnh viễn");
  await pressButton(page, "Khoá và làm thẻ mới");
  await expect(page.getByLabel("Số thẻ", { exact: true })).toBeVisible();
  await expect(page.getByLabel("Số thẻ", { exact: true })).not.toHaveText(before!);
});

test("opens a savings deposit and closes it early", async ({ page }) => {
  await register(page);
  await page.getByRole("button", { name: "Tiết kiệm", exact: true }).click();
  await pressButton(page, "Mở sổ mới");
  await field(page, "Số tiền gửi").fill("5000000");
  await page.getByRole("radio", { name: "6 tháng" }).click();
  await pressButton(page, "Tiếp tục");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Sổ 6 tháng" })).toBeVisible();
  await pressButton(page, "Tất toán trước hạn");
  await pressButton(page, "Vẫn tất toán");
  await confirmPin(page);
  await expect(text(page, "Ngày đóng")).toBeVisible();
});

test("fills a jar and takes the money out again", async ({ page }) => {
  await register(page);
  await pressButton(page, /Hũ Lộc/);
  await pressButton(page, "Tạo hũ mới");
  await field(page, "Để dành cho việc gì?").fill("Đi Đà Lạt");
  await field(page, "Số tiền cần có").fill("5000000");
  await field(page, "Muốn có trước ngày").fill("30/06/2029");
  await pressButton(page, "Tạo hũ");
  await pressButton(page, "Bỏ thêm");
  await press(page, "2000000");
  await pressButton(page, "Bỏ vào hũ");
  await expect(page.getByLabel("Tiền trong hũ")).toHaveText("2.000.000đ");
  await pressButton(page, "Đóng hũ");
  await page.getByRole("dialog").getByRole("button", { name: "Đóng hũ", exact: true }).click();
  await expect(text(page, "Chưa có hũ nào")).toBeVisible();
});

test("sets a budget", async ({ page }) => {
  await register(page);
  await page.getByRole("tab", { name: "Chi tiêu" }).click();
  await pressButton(page, /Đặt ngân sách tháng/);
  await field(page, "Ăn uống").fill("3000000");
  await pressButton(page, "Lưu ngân sách");
  await expect(text(page, "Còn 3.000.000đ trong ngân sách 3.000.000đ")).toBeVisible();
});

test("explains an empty account and a broken connection", async ({ page }) => {
  await register(page, { deposit: false });
  await page.getByRole("tab", { name: "Giao dịch" }).click();
  await expect(text(page, "Giao dịch đầu tiên sẽ hiện ở đây.")).toBeVisible();
  await page.getByRole("tab", { name: "Tài khoản" }).click();
  await pressButton(page, "Khoá app");
  await page.route("**/api/v1/transfers*", (route) => route.abort());
  await press(page, PIN);
  await page.getByRole("tab", { name: "Giao dịch" }).click();
  await expect(text(page, "Chưa tải được dữ liệu").last()).toBeVisible();
});
