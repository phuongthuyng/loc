import { expect, test } from "@playwright/test";
import { newCustomer, openApp, register } from "./helpers";

const SEND = "Gửi tới điện thoại để duyệt";

test("sends money inside Lộc and shows it on the statement", async ({ page }) => {
  const receiver = await newCustomer("Lê Quốc Tuấn");
  const app = await openApp(await register(page));
  await page.getByRole("link", { name: "Chuyển tiền" }).first().click();
  await page.getByLabel("Số tài khoản").fill(receiver.phone);
  await expect(page.getByText(/quốc tuấn|quoc tuan/i)).toBeVisible();
  await page.getByLabel("Số tiền").fill("1500000");
  await expect(page.getByText("Một triệu năm trăm nghìn đồng")).toBeVisible();
  await expect(page.getByText("8.500.000đ")).toBeVisible();
  await page.getByLabel("Nội dung").fill("Tiền vé xe");
  await page.getByRole("button", { name: SEND }).click();
  await expect(page.getByRole("heading", { name: "Mở điện thoại để duyệt" })).toBeVisible();
  await app.approve();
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
  const app = await openApp(await register(page));
  const send = async (account: string) => {
    await page.goto("/transfer");
    await page.getByLabel("Ngân hàng").selectOption("VCB");
    await page.getByLabel("Số tài khoản").fill(account);
    await page.getByLabel("Số tiền").fill("200000");
    await page.getByRole("button", { name: SEND }).click();
    await expect(page.getByRole("heading", { name: "Mở điện thoại để duyệt" })).toBeVisible();
    await app.approve();
  };
  await send("0011223377");
  await expect(page.getByRole("heading", { name: "Đã chuyển 200.000đ" })).toBeVisible({ timeout: 30_000 });
  await send("0011223301");
  await expect(page.getByText("không có số tài khoản này")).toBeVisible({ timeout: 30_000 });
  await expect(page.getByText("9.800.000đ")).toBeVisible();
});

test("prepares one transfer when the answer of the first try is lost", async ({ page }) => {
  const receiver = await newCustomer("Lê Quốc Tuấn");
  const app = await openApp(await register(page));
  await page.goto("/transfer");
  await page.getByLabel("Số tài khoản").fill(receiver.phone);
  await page.getByLabel("Số tiền").fill("300000");
  await page.route("**/api/bank/web-orders/transfers", async (route) => {
    await route.fetch();
    await route.abort();
  }, { times: 1 });
  await page.getByRole("button", { name: SEND }).click();
  await expect(page.getByText("Lộc không trừ tiền hai lần")).toBeVisible();
  await page.getByRole("button", { name: SEND }).click();
  await expect(page.getByRole("heading", { name: "Mở điện thoại để duyệt" })).toBeVisible();
  expect(await app.waiting()).toHaveLength(1);
  await app.approve();
  await expect(page.getByRole("heading", { name: "Đã chuyển 300.000đ" })).toBeVisible();
  await expect(page.getByText("9.700.000đ")).toBeVisible();
});

test("moves nothing when the phone says no", async ({ page }) => {
  const receiver = await newCustomer("Lê Quốc Tuấn");
  const app = await openApp(await register(page));
  await app.save("LOC", receiver.phone, "Tuấn");
  await page.goto("/transfer");
  await page.getByRole("button", { name: /^T Tuấn|Tuấn Lộc/ }).click();
  await page.getByLabel("Số tiền").fill("300000");
  await page.getByRole("button", { name: SEND }).click();
  await expect(page.getByRole("heading", { name: "Mở điện thoại để duyệt" })).toBeVisible();
  await app.decline();
  await expect(page.getByRole("heading", { name: "Lệnh chưa được duyệt" })).toBeVisible();
  await page.goto("/recipients");
  await expect(page.getByRole("row", { name: /LÊ QUỐC TUẤN/i })).toContainText("Hay chuyển");
  await page.goto("/overview");
  await expect(page.getByText("10.000.000đ").first()).toBeVisible();
});
