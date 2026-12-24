import { expect, test } from "@playwright/test";
import { confirmPin, newCustomer, register } from "./helpers";

test("sends money inside Lộc and shows it on the statement", async ({ page }) => {
  const receiver = await newCustomer("Lê Quốc Tuấn");
  await register(page);
  await page.getByRole("link", { name: "Chuyển tiền" }).first().click();
  await page.getByLabel("Số tài khoản").fill(receiver.phone);
  await expect(page.getByText(/quốc tuấn|quoc tuan/i)).toBeVisible();
  await page.getByLabel("Số tiền").fill("1500000");
  await expect(page.getByText("Một triệu năm trăm nghìn đồng")).toBeVisible();
  await expect(page.getByText("8.500.000đ")).toBeVisible();
  await page.getByLabel("Nội dung").fill("Tiền vé xe");
  await page.getByRole("button", { name: "Tiếp tục" }).click();
  await confirmPin(page, /^Chuyển/, "111111");
  await expect(page.getByRole("dialog").getByText("Mã PIN chưa đúng")).toBeVisible();
  await confirmPin(page, /^Chuyển/);
  await expect(page.getByRole("heading", { name: "Đã chuyển 1.500.000đ" })).toBeVisible();

  await page.getByRole("button", { name: "Gửi tra soát" }).click();
  await page.getByLabel("Kể lại chuyện đã xảy ra").fill("Chuyển nhầm người");
  await page.getByRole("button", { name: "Gửi tra soát" }).click();
  await expect(page.getByText("Đã tiếp nhận")).toBeVisible();

  await page.getByRole("link", { name: "Tài khoản", exact: true }).click();
  const row = page.getByRole("row").filter({ hasText: "−1.500.000đ" });
  await expect(row).toContainText("8.500.000đ");
  const download = page.waitForEvent("download");
  await page.getByRole("button", { name: "Tải sao kê" }).click();
  expect((await download).suggestedFilename()).toMatch(/^sao-ke-loc-\d{4}-\d{2}\.csv$/);
});

test("waits for another bank and explains a refusal", async ({ page }) => {
  await register(page);
  const send = async (account: string) => {
    await page.goto("/transfer");
    await page.getByLabel("Ngân hàng").selectOption("VCB");
    await page.getByLabel("Số tài khoản").fill(account);
    await page.getByLabel("Tên người nhận").fill("DO LAN PHUONG");
    await page.getByLabel("Số tiền").fill("200000");
    await page.getByRole("button", { name: "Tiếp tục" }).click();
    await confirmPin(page, /^Chuyển/);
  };
  await send("0011223377");
  await expect(page.getByRole("heading", { name: "Đã chuyển 200.000đ" })).toBeVisible({ timeout: 30_000 });
  await send("0011223301");
  await expect(page.getByText("không có số tài khoản này")).toBeVisible({ timeout: 30_000 });
  await expect(page.getByText("9.800.000đ")).toBeVisible();
});

test("does not send twice when the answer of the first try is lost", async ({ page }) => {
  const receiver = await newCustomer("Lê Quốc Tuấn");
  await register(page);
  await page.goto("/transfer");
  await page.getByLabel("Số tài khoản").fill(receiver.phone);
  await page.getByLabel("Số tiền").fill("300000");
  await page.getByRole("button", { name: "Tiếp tục" }).click();
  await page.route("**/api/bank/transfers", async (route) => {
    if (route.request().method() !== "POST") return route.continue();
    await route.fetch();
    await route.abort();
  }, { times: 1 });
  await confirmPin(page, /^Chuyển/);
  await expect(page.getByText("Lộc không trừ tiền hai lần")).toBeVisible();
  await confirmPin(page, /^Chuyển/);
  await expect(page.getByRole("heading", { name: "Đã chuyển 300.000đ" })).toBeVisible();
  await expect(page.getByText("9.700.000đ")).toBeVisible();
});
