import { randomInt, randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { expect, type Page } from "@playwright/test";

export const PIN = "246810";
const API = `${process.env.E2E_API_URL ?? "http://localhost:8080"}/api/v1`;

export const newPhone = () => `09${String(randomInt(10 ** 8)).padStart(8, "0")}`;

export async function press(page: Page, digits: string) {
  for (const digit of digits) await page.getByRole("button", { name: digit, exact: true }).click();
}

export const field = (page: Page, name: string) => page.getByRole("textbox", { name, exact: true });

/** Screens below the current one stay in the document, so their text does not count. */
export const text = (page: Page, what: string | RegExp, options?: { exact: boolean }) => page.getByText(what, options).filter({ visible: true });

export const pressButton = (page: Page, name: string | RegExp) => page.getByRole("button", { name }).click();

/** The code is on the screen, because no message is sent. */
export async function typeCode(page: Page) {
  await expect(text(page, "Nhập mã OTP")).toBeVisible();
  await press(page, /\d{6}/.exec(await text(page, /Mã của bạn là/).innerText())![0]);
  await pressButton(page, "Xác nhận");
}

export async function useSampleCard(page: Page, photo = "Rõ nét") {
  await pressButton(page, /dùng thẻ mẫu/);
  await field(page, "Họ và tên trên thẻ").fill("Trần Thu Hà");
  await page.getByRole("radio", { name: photo }).click();
  await pressButton(page, "Dùng thẻ này");
  await pressButton(page, /dùng ảnh mẫu/);
}

export async function register(page: Page, { deposit = true } = {}) {
  const phone = newPhone();
  await page.goto("/");
  await pressButton(page, "Mở tài khoản");
  await expect(page.getByRole("heading", { name: "Số điện thoại của bạn" })).toBeVisible();
  await press(page, phone);
  await pressButton(page, "Nhận mã OTP");
  await typeCode(page);
  await useSampleCard(page);
  await pressButton(page, "Thông tin đúng, mở tài khoản");
  await expect(page.getByRole("heading", { name: "Đặt mã PIN" })).toBeVisible();
  await press(page, PIN);
  await expect(page.getByRole("heading", { name: "Nhập lại mã PIN" })).toBeVisible();
  await press(page, PIN);
  await pressButton(page, "Vào trang chủ");
  await expect(page.getByRole("heading", { name: "Chào Hà" })).toBeVisible();
  if (deposit) {
    await pressButton(page, "Nạp 10 triệu tiền thử");
    await expect(page.getByLabel("Số dư khả dụng")).toHaveText("10.000.000đ");
  }
  return phone;
}

/** Types the PIN into the sheet that asks for it. */
export async function confirmPin(page: Page, pin = PIN) {
  const sheet = page.getByRole("dialog");
  await expect(sheet.getByRole("progressbar", { name: "Mã PIN" })).toBeVisible();
  for (const digit of pin) await sheet.getByRole("button", { name: digit, exact: true }).click();
}

export async function api<T>(method: string, path: string, body?: unknown, token?: string): Promise<T> {
  const response = await fetch(API + path, {
    method,
    headers: { "Content-Type": "application/json", "Idempotency-Key": randomUUID(), ...(token && { Authorization: `Bearer ${token}` }) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`${method} ${path}: ${response.status} ${await response.text()}`);
  return (response.status === 204 ? undefined : response.json()) as Promise<T>;
}

type Tokens = { accessToken: string };

export async function newCustomer(fullName: string) {
  const phone = newPhone();
  const { id } = await api<{ id: string }>("POST", "/auth/codes", { phone, purpose: "REGISTER" });
  const { code } = await api<{ code: string }>("GET", `/auth/demo-codes/${id}`);
  const { proof } = await api<{ proof: string }>("POST", `/auth/codes/${id}/verification`, { code });
  const { accessToken } = await api<Tokens>("POST", "/auth/register", { phoneProof: proof, fullName, pin: PIN });
  return { phone, token: accessToken };
}

export const signInElsewhere = (phone: string, device: string) => api<Tokens>("POST", "/auth/login", { phone, pin: PIN, device, deviceId: randomUUID() });

/** What the website does for a signed-in customer. */
export async function website(phone: string) {
  const { accessToken } = await api<Tokens>("POST", "/auth/login", { phone, pin: PIN, device: "Chrome trên Windows" });
  return {
    transfer: (toAccountNo: string, toName: string, amount: number) => api<{ id: string }>("POST", "/web-orders/transfers", { toBank: "LOC", toAccountNo, toName, amount }, accessToken),
    order: (id: string) => api<{ status: string }>("GET", `/web-orders/${id}`, undefined, accessToken),
  };
}

export const askToSignIn = (phone: string) => api<{ id: string; secret: string }>("POST", "/auth/web-sign-ins", { phone, browser: "Chrome trên Mac" });

/** Opens a shop, has an employee approve it, and returns the id of an order that waits for its payment. */
export async function newOrder(shopName: string, amount: number) {
  const { token } = await newCustomer("Nguyễn Minh Anh");
  const shop = await api<{ id: string }>("POST", "/merchants", { name: shopName, taxCode: "0318000215", representative: "Nguyễn Minh Anh" }, token);
  await api("PUT", `/merchants/${shop.id}/payout-account`, { bank: "VCB", accountNo: "00123477", name: "NGUYEN MINH ANH", pin: PIN }, token);
  const email = "trang.phan@loc.example";
  const password = /^LOC_DEMO_STAFF_PASSWORD=(.+)$/m.exec(readFileSync("../.env", "utf8"))![1]!.trim();
  const { code } = await api<{ code: string }>("GET", `/staff/auth/demo-code?email=${email}`);
  const { accessToken } = await api<Tokens>("POST", "/staff/auth/sign-in", { email, password, code });
  await api("POST", `/staff/merchants/${shop.id}/approval`, undefined, accessToken);
  const { key } = await api<{ key: string }>("POST", `/merchants/${shop.id}/api-keys`, { pin: PIN }, token);
  const order = { orderId: `GB-${randomInt(10 ** 6)}`, amount, currency: "VND", description: "Bát ăn cơm men lam, 4 cái", returnUrl: "https://shop.example/orders" };
  return (await api<{ id: string }>("POST", "/payment-requests", order, key)).id;
}
