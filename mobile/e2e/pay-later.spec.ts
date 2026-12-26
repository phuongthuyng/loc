import { expect, test } from "@playwright/test";
import { confirmPin, field, newOrder, press, pressButton, PIN, register, text } from "./helpers";

test("buys on credit, pays the first installment and lowers the limit", async ({ page }) => {
  const order = await newOrder("Điện máy Nam Phong", 1_800_000);
  await register(page);
  await pressButton(page, /^Tất cả$/);
  await pressButton(page, "Trả sau");
  await pressButton(page, "Xem hạn mức của tôi");
  await field(page, "Nghề nghiệp").fill("Nhân viên văn phòng");
  await field(page, "Thu nhập mỗi tháng").fill("18500000");
  await page.getByRole("switch", { name: "Cho Lộc xem lịch sử tín dụng" }).click();
  await pressButton(page, "Gửi xét duyệt");
  await expect(page.getByRole("heading", { name: "Hạn mức của bạn" })).toBeVisible();
  await expect(text(page, "6.000.000đ")).toBeVisible();
  await pressButton(page, "Kích hoạt Trả sau");
  await expect(text(page, "Chưa có khoản nào cần trả")).toBeVisible();

  await page.goto(`/pay/${order}`);
  await press(page, PIN);
  await page.getByRole("radio", { name: "Trả sau" }).click();
  await pressButton(page, "Chọn cách trả");
  await expect(page.getByRole("radio", { name: "3 kỳ, mỗi kỳ 618.000đ" })).toBeChecked();
  await pressButton(page, "Mua, trả 618.000đ mỗi kỳ");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã mua, chưa trừ tiền" })).toBeVisible();
  await expect(text(page, "1.854.000đ")).toBeVisible();
  await pressButton(page, "Xem lịch trả");

  await expect(page.getByLabel("Còn dùng được")).toHaveText("4.200.000đ");
  await page.getByRole("switch", { name: "Tự động trả" }).click();
  await expect(page.getByRole("switch", { name: "Tự động trả" })).toBeChecked();
  await pressButton(page, "Trả kỳ 1 ngay");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã trả kỳ 1" })).toBeVisible();
  await expect(text(page, "2 kỳ, 1.236.000đ")).toBeVisible();
  await pressButton(page, "Về trang chủ");
  await expect(page.getByLabel("Số dư khả dụng")).toHaveText("9.382.000đ");

  await pressButton(page, /^Tất cả$/);
  await pressButton(page, "Trả sau");
  await pressButton(page, "Cài đặt Trả sau");
  await expect(text(page, /Trả hết 1\.200\.000đ đang nợ/)).toBeVisible();
  await field(page, "Hạn mức muốn dùng").fill("5000000");
  await pressButton(page, "Lưu hạn mức");
  await pressButton(page, "Quay lại");
  await expect(page.getByLabel("Còn dùng được")).toHaveText("3.800.000đ");
});
