import { expect, test, type Browser, type Page } from "@playwright/test";
import { confirmPin, employee, newCustomer, PIN, reconcileToday, register } from "./helpers";

test.describe.configure({ mode: "serial" });

let owner: Page;
let link: string;

const go = (page: Page, name: string) => page.getByRole("navigation", { name: "Chính" }).getByRole("link", { name }).click();

async function signIn(browser: Browser, phone: string) {
  const page = await (await browser.newContext()).newPage();
  await page.goto("/login?next=/shop");
  await page.getByLabel("Số điện thoại").fill(phone);
  await page.getByLabel("Mã PIN 6 số").fill(PIN);
  await page.getByRole("button", { name: "Đăng nhập", exact: true }).click();
  return page;
}

test.beforeAll(async ({ browser }) => {
  owner = await (await browser.newContext()).newPage();
  await register(owner, { deposit: false });
});

test("opens a shop", async () => {
  await owner.getByRole("link", { name: "Cửa hàng của tôi" }).click();
  await owner.getByLabel("Tên cửa hàng").fill("Gốm Bát Nhỏ");
  await owner.getByLabel("Mã số thuế").fill("0318000215");
  await expect(owner.getByLabel("Người đại diện")).toHaveValue("Trần Thu Hà");
  await owner.getByRole("button", { name: "Tiếp tục" }).click();

  await owner.getByLabel("Số tài khoản").fill("00123477");
  await owner.getByLabel("Tên chủ tài khoản").fill("Lê Văn Khác");
  await owner.getByLabel("Mã PIN 6 số").fill(PIN);
  await owner.getByRole("button", { name: "Gửi hồ sơ" }).click();
  await expect(owner.getByText("Tên chủ tài khoản phải trùng")).toBeVisible();
  await owner.getByLabel("Tên chủ tài khoản").fill("tran thu ha");
  await owner.getByLabel("Mã PIN 6 số").fill(PIN);
  await owner.getByRole("button", { name: "Gửi hồ sơ" }).click();

  await expect(owner.getByRole("heading", { name: "Lộc đang duyệt hồ sơ" })).toBeVisible();
  await owner.getByRole("button", { name: "Duyệt ngay" }).click();
  await expect(owner.getByRole("heading", { name: "Gốm Bát Nhỏ" })).toBeVisible();
});

test("closes a payment link and opens it again", async () => {
  await owner.getByRole("link", { name: "Tạo link thanh toán" }).click();
  await owner.getByLabel("Tên khoản thu").fill("Bộ bát men lam");
  await owner.getByLabel("Số tiền").fill("630000");
  await owner.getByLabel("Mã đơn của bạn").fill("GB-2048");
  await owner.getByRole("button", { name: "Tạo link" }).click();
  await expect(owner.getByRole("heading", { name: "Đơn GB-2048" })).toBeVisible();
  link = (await owner.getByText(/\/pay\/pay_/).textContent())!;

  await owner.getByRole("button", { name: "Tắt link" }).click();
  await owner.getByRole("dialog").getByRole("button", { name: "Tắt link" }).click();
  await expect(owner.getByRole("heading", { name: "Link thanh toán đã hết hạn" })).toBeVisible();
  await owner.getByRole("button", { name: "Mở lại link" }).click();
  await expect(owner.getByText(link)).toBeVisible();
});

test("sees the payment and gives a part back", async ({ page }) => {
  await page.goto(new URL(link).pathname);
  await page.getByRole("button", { name: "Tạo mã QR" }).click();
  await expect(page.getByRole("heading", { name: "Đã nhận 630.000đ" })).toBeVisible({ timeout: 30_000 });

  await expect(owner.getByText("624.960đ")).toBeVisible();
  await owner.getByRole("button", { name: "Hoàn tiền" }).click();
  const dialog = owner.getByRole("dialog");
  await dialog.getByRole("button", { name: "Hoàn một phần" }).click();
  await dialog.getByLabel("Số tiền hoàn").fill("700000");
  await dialog.getByLabel("Lý do").fill("Khách trả lại 2 đĩa");
  await expect(dialog.getByRole("button", { name: "Hoàn 700.000đ" })).toBeDisabled();
  await dialog.getByLabel("Số tiền hoàn").fill("240000");
  await dialog.getByRole("button", { name: "Hoàn 240.000đ" }).click();
  await expect(owner.getByText("Hoàn một phần")).toBeVisible({ timeout: 30_000 });

  await go(owner, "Tổng quan");
  await expect(owner.getByText("1 đơn tạo hôm nay")).toBeVisible();
});

test("gets the money of the day", async () => {
  await go(owner, "Tiền về");
  const accountant = await employee("my.nguyen");
  await expect(async () => {
    await reconcileToday(accountant);
    await owner.reload();
    await expect(owner.getByRole("table").getByText("384.960đ")).toBeVisible({ timeout: 3000 });
  }).toPass({ timeout: 50_000, intervals: [8000] });
  await owner.getByRole("table").getByRole("link").click();
  await expect(owner.getByText("2 khoản trong kỳ")).toBeVisible();
  await expect(owner.getByText("Vietcombank · 00123477")).toBeVisible();
});

test("shows a clerk only the work of a clerk", async ({ browser }) => {
  const { phone } = await newCustomer("Lê Thanh Tùng");
  await go(owner, "Cài đặt");
  await owner.getByLabel("Số điện thoại").fill(phone);
  await owner.getByRole("button", { name: "Thêm vào cửa hàng" }).click();
  await expect(owner.getByRole("cell", { name: "Lê Thanh Tùng", exact: true })).toBeVisible();

  const clerk = await signIn(browser, phone);
  await expect(clerk.getByRole("heading", { name: "Gốm Bát Nhỏ" })).toBeVisible();
  await expect(clerk.getByRole("link", { name: "Cài đặt" })).toHaveCount(0);
  await clerk.getByRole("link", { name: "GB-2048" }).click();
  await expect(clerk.getByText("Khách đã trả")).toBeVisible();
  await expect(clerk.getByRole("button", { name: "Hoàn tiền" })).toHaveCount(0);

  await owner.getByRole("button", { name: "Bỏ quyền của Lê Thanh Tùng" }).click();
  await owner.getByRole("dialog").getByRole("button", { name: "Bỏ quyền" }).click();
  await expect(owner.getByRole("cell", { name: "Lê Thanh Tùng", exact: true })).toHaveCount(0);
  await clerk.goto("/shop");
  await expect(clerk.getByRole("heading", { name: "Mở cổng thanh toán" })).toBeVisible();
});

test("shows an API key once and records webhook tries", async () => {
  await go(owner, "Tích hợp API");
  await owner.getByRole("button", { name: "Tạo khoá mới" }).click();
  await confirmPin(owner, "Tạo khoá");
  const secret = owner.getByRole("dialog", { name: "Khoá API mới" });
  const key = (await secret.getByText(/^loc_/).textContent())!;
  await secret.getByRole("button", { name: "Đóng" }).click();
  await expect(owner.getByText("Đang dùng")).toBeVisible();
  await expect(owner.getByText(key)).toHaveCount(0);
  await owner.getByRole("button", { name: "Thu hồi" }).click();
  await owner.getByRole("dialog").getByRole("button", { name: "Thu hồi" }).click();
  await expect(owner.getByText("Đã thu hồi")).toBeVisible();

  await owner.getByLabel("Địa chỉ nhận thông báo").fill("http://localhost:9/webhooks");
  await owner.getByRole("button", { name: "Lưu" }).click();
  await owner.getByRole("dialog", { name: "Mã bí mật của webhook" }).getByRole("button", { name: "Đóng" }).click();
  await owner.getByRole("button", { name: "Gửi thử" }).click();
  await expect(owner.getByText("Đang gửi lại").last()).toBeVisible({ timeout: 30_000 });
  await expect(owner.getByText(/Không kết nối được tới website/)).toBeVisible();
});
