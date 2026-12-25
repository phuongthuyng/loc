import { randomInt, randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { expect, type Page } from "@playwright/test";

export const PIN = "246810";
const API = `${process.env.E2E_API_URL ?? "http://localhost:8080"}/api/v1`;

export const newPhone = () => `09${String(randomInt(10 ** 8)).padStart(8, "0")}`;

export async function register(page: Page, { name = "Trần Thu Hà", deposit = true } = {}) {
  const phone = newPhone();
  await page.goto("/register");
  await page.getByLabel("Họ và tên").fill(name);
  await page.getByLabel("Số điện thoại").fill(phone);
  await page.getByLabel("Đặt mã PIN 6 số").fill(PIN);
  await page.getByLabel("Nhập lại mã PIN").fill(PIN);
  await page.getByRole("button", { name: "Mở tài khoản" }).click();
  await expect(page.getByRole("heading", { name: "Chào Hà" })).toBeVisible();
  if (deposit) {
    await page.getByRole("button", { name: "Nạp 10 triệu tiền thử" }).click();
    await expect(page.getByText("10.000.000đ").first()).toBeVisible();
  }
  return phone;
}

export async function confirmPin(page: Page, button: string | RegExp, pin = PIN) {
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("Mã PIN 6 số").fill(pin);
  await dialog.getByRole("button", { name: button }).click();
}

export async function api<T>(method: string, path: string, body?: unknown, token?: string): Promise<T> {
  const response = await fetch(API + path, {
    method,
    headers: { "Content-Type": "application/json", "Idempotency-Key": randomUUID(), ...(token && { Authorization: `Bearer ${token}` }) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`${method} ${path}: ${response.status} ${await response.text()}`);
  return response.json();
}

type Tokens = { accessToken: string };

export const newCustomer = async (fullName: string) => {
  const phone = newPhone();
  const { accessToken } = await api<Tokens>("POST", "/auth/register", { phone, fullName, pin: PIN });
  return { phone, token: accessToken };
};

export async function employee(name: string) {
  const email = `${name}@loc.example`;
  const password = /^LOC_DEMO_STAFF_PASSWORD=(.+)$/m.exec(readFileSync("../.env", "utf8"))![1]!.trim();
  const { code } = await api<{ code: string }>("GET", `/staff/auth/demo-code?email=${email}`);
  return (await api<Tokens>("POST", "/staff/auth/sign-in", { email, password, code })).accessToken;
}

/** Opens a shop, has an employee approve it, and returns its API key. */
export async function newShop(name: string) {
  const { token } = await newCustomer("Nguyễn Minh Anh");
  const shop = await api<{ id: string }>("POST", "/merchants", { name, taxCode: "0318000215", representative: "Nguyễn Minh Anh" }, token);
  await api("PUT", `/merchants/${shop.id}/payout-account`, { bank: "VCB", accountNo: "00123477", name: "NGUYEN MINH ANH", pin: PIN }, token);
  await api("POST", `/staff/merchants/${shop.id}/approval`, undefined, await employee("trang.phan"));
  return (await api<{ key: string }>("POST", `/merchants/${shop.id}/api-keys`, { pin: PIN }, token)).key;
}

/** Compares today with the bank statement, which also starts the payouts of the shops. */
export async function reconcileToday(accountant: string) {
  const date = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Ho_Chi_Minh" }).format(new Date());
  await api("POST", "/staff/reconciliation-runs", { date }, accountant);
}

export const newOrder = async (key: string, amount: number) => {
  const { id } = await api<{ id: string }>("POST", "/payment-requests", {
    orderId: `GB-${randomInt(10 ** 6)}`, amount, currency: "VND", description: "Bát ăn cơm men lam, 4 cái", returnUrl: "https://shop.example/orders",
  }, key);
  return `/pay/${id}`;
};
