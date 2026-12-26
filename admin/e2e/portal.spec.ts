import { randomInt } from "node:crypto";
import { expect, test, type Page } from "@playwright/test";
import { api, authenticatorCode, go, newCustomer, newIdentityCheck, newShop, signIn, transfer, type Transfer } from "./helpers";

test.describe.configure({ mode: "serial" });

const run = randomInt(10 ** 6);

let reviewer: Page;
let operations: Page;
let accountant: Page;
let admin: Page;
let secondAdmin: Page;

const dialog = (page: Page) => page.getByRole("dialog");

test("refuses a wrong code", async ({ page }) => {
  await page.goto("/transfers");
  await expect(page).toHaveURL(/sign-in\?next=%2Ftransfers/);
  await page.getByLabel("Email công việc").fill("nobody@loc.example");
  await page.getByLabel("Mật khẩu").fill("not the password");
  await page.getByLabel("Mã xác thực 6 số").fill("000000");
  await page.getByRole("button", { name: "Đăng nhập", exact: true }).click();
  await expect(page.getByRole("alert")).toContainText("chưa đúng");
});

test("a reviewer looks at the photos and decides", async ({ browser }) => {
  const name = `Vũ Hải Nam ${"ABCDEFGH"[run % 8]}${"ABCDEFGH"[(run >> 3) % 8]}${"ABCDEFGH"[(run >> 6) % 8]}`;
  await newIdentityCheck(name);
  reviewer = await signIn(browser, "Phan Thu Trang");
  await go(reviewer, "Duyệt hồ sơ");
  await reviewer.getByRole("link", { name }).click();
  await expect(reviewer.getByText("Khuôn mặt khớp 82%, ngưỡng tự duyệt 90%")).toBeVisible();
  await reviewer.getByRole("button", { name: "Chân dung" }).click();
  await expect(dialog(reviewer).getByRole("img", { name: "Chân dung" })).toBeVisible();
  await dialog(reviewer).getByText("Đóng", { exact: true }).click();
  await reviewer.getByRole("button", { name: "Duyệt hồ sơ" }).click();
  await expect(reviewer.getByText(`Đã duyệt ${name}`)).toBeVisible();
});

test("a reviewer approves a shop and asks another for more", async () => {
  const ready = await newShop(`Bếp Bà Tư ${run}`, "NGUYEN THI MAY");
  const incomplete = await newShop(`Tiệm Len Nhà Mây ${run}`);
  await go(reviewer, "Duyệt hồ sơ");
  await reviewer.getByRole("button", { name: /^Cửa hàng/ }).click();

  await reviewer.getByRole("link", { name: `Tiệm Len Nhà Mây ${run}` }).click();
  await expect(reviewer).toHaveURL(new RegExp(incomplete));
  await expect(reviewer.getByRole("button", { name: "Duyệt cửa hàng" })).toBeDisabled();
  await reviewer.getByRole("button", { name: "Yêu cầu bổ sung" }).click();
  await dialog(reviewer).getByLabel("Nói với cửa hàng").fill("Thêm tài khoản nhận tiền");
  await dialog(reviewer).getByRole("button", { name: "Gửi cho cửa hàng" }).click();
  await expect(reviewer.getByRole("link", { name: `Tiệm Len Nhà Mây ${run}` })).toBeHidden();

  await reviewer.getByRole("link", { name: `Bếp Bà Tư ${run}` }).click();
  await expect(reviewer).toHaveURL(new RegExp(ready));
  await reviewer.getByRole("button", { name: "Duyệt cửa hàng" }).click();
  await expect(reviewer.getByText(`Đã duyệt Bếp Bà Tư ${run}`)).toBeVisible();
});

test("a role only reaches its own pages", async () => {
  await expect(reviewer.getByRole("navigation", { name: "Chính" }).getByRole("link")).toHaveText(["Tổng quan", "Duyệt hồ sơ", "Cửa hàng"]);
  await reviewer.goto("/journal");
  await expect(reviewer.getByText("Bạn không có quyền xem sổ cái")).toBeVisible();
});

test("two employees give the money of a wrong transfer back", async ({ browser }) => {
  const sender = await newCustomer("Trần Thu Hà", 5_000_000);
  const receiver = await newCustomer("Lê Văn Nhận");
  const wrong = await transfer(sender.token, "LOC", receiver.accountNo, "Lê Văn Nhận", 1_250_000);
  const { id } = await api<{ id: string }>("POST", "/disputes", { transferId: wrong.id, reason: "WRONG_RECEIVER", text: "Tôi bấm nhầm người trong danh bạ" }, sender.token);

  operations = await signIn(browser, "Lê Khánh Chi");
  await go(operations, "Tra soát");
  await operations.getByRole("link", { name: `TS ${id.slice(0, 8).toUpperCase()}` }).click();
  await expect(operations.getByText("Tôi bấm nhầm người trong danh bạ")).toBeVisible();
  await expect(operations.getByRole("cell", { name: "Nợ 1.250.000đ, Có 1.250.000đ" })).toBeVisible();
  await operations.getByRole("button", { name: "Nhận xử lý" }).click();
  await operations.getByRole("button", { name: "Đề nghị hoàn tác 1.250.000đ" }).click();
  await dialog(operations).getByLabel("Lý do").fill("Người nhận xác nhận không quen khách");
  await dialog(operations).getByRole("button", { name: "Gửi yêu cầu" }).click();
  await expect(operations.getByText("Đang chờ người thứ hai duyệt")).toBeVisible();

  await go(operations, "Chờ duyệt");
  await operations.getByRole("link", { name: `Hoàn tác ${wrong.reference}` }).click();
  await expect(operations.getByRole("button", { name: "Rút yêu cầu" })).toBeVisible();
  await expect(operations.getByRole("button", { name: /Duyệt/ })).toBeHidden();

  admin = await signIn(browser, "Đỗ Minh Quân");
  await go(admin, "Chờ duyệt");
  await admin.getByRole("link", { name: `Hoàn tác ${wrong.reference}` }).click();
  await expect(admin.getByRole("button", { name: "Từ chối", exact: true })).toBeDisabled();
  await admin.getByRole("button", { name: "Duyệt và ghi bút toán đảo" }).click();
  await expect(admin.getByText("Đã duyệt", { exact: true })).toBeVisible();

  await admin.goto(`/transfers/${wrong.reference}`);
  await expect(admin.getByText("Đã hoàn tác").first()).toBeVisible();
  const { ledgerBalance } = await api<{ ledgerBalance: { amount: string } }>("GET", "/accounts/me", undefined, sender.token);
  expect(Number(ledgerBalance.amount)).toBe(5_000_000);
});

test("an accountant proposes how to fix a mismatch", async ({ browser }) => {
  const sender = await newCustomer("Vũ Hải Nam", 5_000_000);
  const lost = await transfer(sender.token, "VCB", "0011223308", "NGUYEN VAN AN", 580_000);
  await expect.poll(async () => (await api<Transfer>("GET", `/transfers/${lost.id}`, undefined, sender.token)).status, { timeout: 30_000 }).toBe("SUCCEEDED");

  accountant = await signIn(browser, "Nguyễn Hà My");
  await go(accountant, "Đối soát");
  await expect(async () => {
    await accountant.getByRole("button", { name: "Chạy đối soát" }).click();
    const today = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Ho_Chi_Minh" }).format(new Date());
    await dialog(accountant).getByLabel("Ngày").fill(today);
    await dialog(accountant).getByRole("button", { name: "Chạy", exact: true }).click();
    await expect(dialog(accountant)).toBeHidden();
    await expect(accountant.getByRole("link", { name: lost.reference })).toBeVisible({ timeout: 3000 });
  }).toPass({ timeout: 50_000, intervals: [8000] });

  await accountant.getByRole("link", { name: lost.reference }).click();
  await accountant.getByRole("button", { name: "Đề nghị cách xử lý" }).click();
  await dialog(accountant).getByLabel(/Ghi khoản lệch/).check();
  await dialog(accountant).getByLabel("Lý do").fill("Chờ ngân hàng làm rõ");
  await dialog(accountant).getByRole("button", { name: "Gửi yêu cầu" }).click();
  await expect(accountant.getByText("Đã gửi, chờ Quản trị duyệt")).toBeVisible();

  await go(admin, "Chờ duyệt");
  await admin.getByRole("link", { name: `Xử lý lệch ${lost.reference}` }).click();
  await admin.getByRole("button", { name: "Duyệt và ghi bút toán" }).click();
  await expect(admin.getByText("Đã duyệt", { exact: true })).toBeVisible();
  await accountant.reload();
  await expect(accountant.getByRole("cell", { name: "Đã xong" }).first()).toBeVisible();
  await expect(accountant.getByRole("status", { name: "Đang tải" })).toHaveCount(0);
  await expect(accountant.getByRole("link", { name: lost.reference })).toBeHidden();
  await go(accountant, "Sổ cái");
  await expect(accountant.getByRole("heading", { name: "Đối soát: Chuyển tiền" }).first()).toBeVisible();
});

test("a new employee is invited and signs in with their own phone", async ({ browser, page }) => {
  const email = `new.${run}@loc.example`;
  await go(admin, "Phân quyền");
  await admin.getByRole("button", { name: "Mời nhân viên" }).click();
  await dialog(admin).getByLabel("Họ và tên").fill(`Ngô Bảo Châu ${run}`);
  await dialog(admin).getByLabel("Email công việc").fill(email);
  await dialog(admin).getByLabel("Lý do").fill("Thêm người trực tối");
  await dialog(admin).getByRole("button", { name: "Gửi yêu cầu" }).click();
  await expect(dialog(admin)).toBeHidden();

  secondAdmin = await signIn(browser, "Hoàng Thu Thảo");
  await go(secondAdmin, "Chờ duyệt");
  await secondAdmin.getByRole("link", { name: `Mời Ngô Bảo Châu ${run}` }).click();
  await secondAdmin.getByRole("button", { name: "Duyệt", exact: true }).click();
  const code = await dialog(secondAdmin).getByText(/^\S+$/).last().textContent();

  await page.goto(`/setup?email=${encodeURIComponent(email)}`);
  await page.getByLabel("Mã mời").fill(code!);
  await page.getByLabel("Mật khẩu mới").fill("tro-ly-buoi-toi");
  await page.getByRole("button", { name: "Tiếp tục" }).click();
  await expect(page.getByRole("img", { name: /Mã QR/ })).toBeVisible();
  const secret = await page.getByText(/^[A-Z2-7]{32}$/).textContent();
  await page.getByRole("link", { name: "Đã nối, đăng nhập" }).click();
  await page.getByLabel("Email công việc").fill(email);
  await page.getByLabel("Mật khẩu").fill("tro-ly-buoi-toi");
  await page.getByLabel("Mã xác thực 6 số").fill(authenticatorCode(secret!));
  await page.getByRole("button", { name: "Đăng nhập", exact: true }).click();
  await expect(page.getByText(`Ngô Bảo Châu ${run}`)).toBeVisible();
  await page.getByRole("button", { name: "Đăng xuất" }).click();
  await expect(page.getByRole("heading", { name: "Đăng nhập nhân viên" })).toBeVisible();
});

test("every step is in the audit log", async () => {
  await go(admin, "Nhật ký");
  await admin.getByRole("button", { name: "Thay đổi tiền" }).click();
  await admin.getByRole("link", { name: "Duyệt hoàn tác giao dịch" }).first().click();
  await expect(admin.getByText("Vai trò lúc đó")).toBeVisible();
  await admin.getByRole("button", { name: "Đổi quyền" }).click();
  await expect(admin.getByRole("link", { name: "Duyệt mời nhân viên" }).first()).toBeVisible();
});
