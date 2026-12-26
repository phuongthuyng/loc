import { expect, test, type Page } from "@playwright/test";
import { confirmPin, field, newCustomer, press, pressButton, register, text } from "./helpers";

/** The last two digits of the account number choose how the simulated bank answers. */
async function toOtherBank(page: Page, amount: string, accountNo = "0071000123456") {
  await pressButton(page, "Chuyển tiền");
  await page.getByRole("radio", { name: "Vietcombank" }).click();
  await field(page, "Số tài khoản").fill(accountNo);
  await expect(text(page, "Tên do ngân hàng trả về").or(text(page, /Vietcombank · 0071/)).first()).toBeVisible();
  await pressButton(page, "Tiếp tục");
  await expect(page.getByRole("heading", { name: "Nhập số tiền" })).toBeVisible();
  await press(page, amount);
  await page.getByRole("button", { name: "Tiếp tục" }).last().click();
  await expect(page.getByRole("heading", { name: "Kiểm tra lại" })).toBeVisible();
}

test("sends money to another customer, after a wrong PIN", async ({ page }) => {
  const friend = await newCustomer("Lê Minh Tuấn");
  await register(page);
  await pressButton(page, "Chuyển tiền");
  await field(page, "Số tài khoản").fill(friend.phone);
  await expect(text(page, "Lê Minh Tuấn")).toBeVisible();
  await pressButton(page, "Tiếp tục");
  await expect(page.getByRole("heading", { name: "Nhập số tiền" })).toBeVisible();
  await press(page, "15");
  await page.getByRole("button", { name: "150.000đ" }).click();
  await expect(text(page, "Một trăm năm mươi nghìn đồng")).toBeVisible();
  await field(page, "Nội dung").fill("Tiền ăn trưa");
  await page.getByRole("button", { name: "Tiếp tục" }).last().click();
  await expect(text(page, "9.850.000đ")).toBeVisible();
  await pressButton(page, "Chuyển 150.000đ");
  await confirmPin(page, "111111");
  await expect(text(page, "Mã PIN chưa đúng.")).toBeVisible();
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã chuyển tiền" })).toBeVisible();
  await pressButton(page, "Về trang chủ");
  await expect(page.getByLabel("Số dư khả dụng")).toHaveText("9.850.000đ");
  await expect(text(page, "−150.000đ")).toBeVisible();

  await page.getByRole("tab", { name: "Giao dịch" }).click();
  await expect(text(page, "Hôm nay", { exact: true })).toBeVisible();
  await pressButton(page, "Tìm giao dịch");
  await field(page, "Tên, danh mục hoặc số tiền").fill("minh tuan");
  await expect(text(page, "1 giao dịch")).toBeVisible();
});

test("follows a transfer until the other bank answers", async ({ page }) => {
  await register(page);
  await toOtherBank(page, "350000");
  await pressButton(page, "Chuyển 350.000đ");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã chuyển tiền" })).toBeVisible({ timeout: 40_000 });
});

test("gives the money back when the other bank refuses", async ({ page }) => {
  await register(page);
  await toOtherBank(page, "350000", "0071000123401");
  await pressButton(page, "Chuyển 350.000đ");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Chưa chuyển được" })).toBeVisible({ timeout: 40_000 });
  await expect(text(page, "Đã trả lại đủ")).toBeVisible();
  await page.getByRole("button", { name: "Về trang chủ" }).click();
  await expect(page.getByLabel("Số dư khả dụng")).toHaveText("10.000.000đ");
});

test("does not send twice when the answer got lost", async ({ page }) => {
  await register(page);
  await toOtherBank(page, "200000");
  const keys: string[] = [];
  await page.route("**/api/v1/transfers", async (route) => {
    if (route.request().method() !== "POST") return route.continue();
    keys.push(route.request().headers()["idempotency-key"]!);
    if (keys.length > 1) return route.continue();
    await route.fetch();
    return route.abort();
  });
  await pressButton(page, "Chuyển 200.000đ");
  await confirmPin(page);
  await expect(text(page, "Lộc không trừ tiền hai lần")).toBeVisible();
  await pressButton(page, "Chuyển 200.000đ");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã chuyển tiền" })).toBeVisible({ timeout: 40_000 });
  expect(new Set(keys).size).toBe(1);
  await pressButton(page, "Về trang chủ");
  await expect(page.getByLabel("Số dư khả dụng")).toHaveText("9.800.000đ");
});

test("refuses a damaged code and shows the own one", async ({ page }) => {
  await register(page);
  await page.evaluate(() => navigator.clipboard.writeText("00020101021238570010A00000072701270006970436011300710001234560208QRIBFTTA53037045802VN6304"));
  await pressButton(page, "Quét QR");
  await pressButton(page, "Dán link thanh toán");
  await expect(text(page, "Đây không phải mã chuyển tiền hoặc thanh toán.")).toBeVisible();
  await pressButton(page, "Mã nhận tiền của tôi");
  await expect(page.getByRole("img", { name: "Mã QR nhận tiền" })).toBeVisible();
});

test("opens a dispute about a transfer", async ({ page }) => {
  const friend = await newCustomer("Lê Minh Tuấn");
  await register(page);
  await pressButton(page, "Chuyển tiền");
  await field(page, "Số tài khoản").fill(friend.phone);
  await expect(text(page, "Lê Minh Tuấn")).toBeVisible();
  await pressButton(page, "Tiếp tục");
  await expect(page.getByRole("heading", { name: "Nhập số tiền" })).toBeVisible();
  await press(page, "50000");
  await page.getByRole("button", { name: "Tiếp tục" }).last().click();
  await pressButton(page, "Chuyển 50.000đ");
  await confirmPin(page);
  await pressButton(page, /Giao dịch này có vấn đề/);
  await page.getByRole("radio", { name: "Chuyển nhầm người" }).click();
  await field(page, "Kể lại chuyện đã xảy ra").fill("Tôi gõ nhầm số điện thoại.");
  await page.getByRole("button", { name: "Gửi tra soát" }).last().click();
  await expect(text(page, "Lộc đã nhận yêu cầu")).toBeVisible();
  await expect(text(page, "Tôi gõ nhầm số điện thoại.")).toBeVisible();
});
