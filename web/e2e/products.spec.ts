import { expect, test } from "@playwright/test";
import { confirmPin, PIN, register } from "./helpers";

test("opens a card, shows its number, freezes it and changes a limit", async ({ page }) => {
  await register(page);
  await page.goto("/cards");
  await page.getByRole("button", { name: "Mở thẻ", exact: true }).click();
  await confirmPin(page, "Mở thẻ");
  await expect(page.getByText("Đang hoạt động")).toBeVisible();

  await page.getByRole("button", { name: "Xem số thẻ" }).click();
  await confirmPin(page, "Xem");
  await expect(page.getByRole("dialog").getByText(/^\d{4} \d{4} \d{4} \d{4}$/)).toBeVisible();
  await page.getByRole("button", { name: "Đóng", exact: true }).click();

  await page.getByRole("button", { name: "Đóng băng thẻ" }).click();
  await expect(page.getByText("Đang đóng băng")).toBeVisible();
  await page.getByRole("button", { name: "Mở băng thẻ" }).click();
  await expect(page.getByText("Đang hoạt động")).toBeVisible();

  await page.getByRole("button", { name: "Thay đổi" }).click();
  await page.getByLabel("Tối đa mỗi ngày").first().fill("50000000");
  await page.getByRole("button", { name: "Lưu hạn mức" }).click();
  await page.getByLabel("Mã PIN 6 số").fill(PIN);
  await page.getByRole("button", { name: "Lưu hạn mức" }).click();
  await expect(page.getByRole("dialog")).toBeHidden();
  await expect(page.getByText("50.000.000đ", { exact: true })).toBeVisible();
});

test("opens a term deposit and closes it early", async ({ page }) => {
  await register(page);
  await page.goto("/savings");
  await page.getByRole("button", { name: "Mở sổ" }).click();
  await page.getByLabel("Số tiền gửi").fill("2000000");
  await page.getByRole("button", { name: "Tiếp tục" }).click();
  await confirmPin(page, /^Gửi/);
  await expect(page.getByRole("heading", { name: "Sổ 12 tháng" })).toBeVisible();
  await page.getByRole("button", { name: "Tất toán" }).click();
  await confirmPin(page, "Tất toán");
  await expect(page.getByText("Tất toán trước hạn, lãi 0đ")).toBeVisible();
});

test("puts money into a jar and takes it back", async ({ page }) => {
  await register(page);
  await page.goto("/savings");
  await page.getByRole("button", { name: "Tạo hũ mới" }).click();
  await page.getByLabel("Để dành cho việc gì?").fill("Đi Đà Lạt");
  await page.getByLabel("Số tiền cần có").fill("1000000");
  await page.getByRole("button", { name: "Tạo hũ", exact: true }).click();
  await page.getByRole("button", { name: /Đi Đà Lạt/ }).click();
  await page.getByLabel("Số tiền").fill("400000");
  await page.getByRole("button", { name: "Bỏ thêm" }).click();
  await expect(page.getByRole("dialog").getByText("40% của 1.000.000đ")).toBeVisible();
  await page.getByRole("button", { name: /^Đóng hũ/ }).click();
  await expect(page.getByRole("dialog")).toBeHidden();
  await page.goto("/account");
  await expect(page.getByRole("row", { name: /Tài khoản Lộc/ })).toContainText("10.000.000đ");
});

test("saves a budget", async ({ page }) => {
  await register(page, { deposit: false });
  await page.goto("/spending");
  await page.getByRole("button", { name: "Đặt ngân sách" }).click();
  await page.getByLabel("Ăn uống").fill("2500000");
  await page.getByRole("button", { name: "Lưu ngân sách" }).click();
  await expect(page.getByText("Còn 2.500.000đ trong ngân sách 2.500.000đ")).toBeVisible();
});
