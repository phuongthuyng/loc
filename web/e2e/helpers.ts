import { randomInt, randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { expect, type Page } from "@playwright/test";

export const PIN = "246810";
const API = `${process.env.E2E_API_URL ?? "http://localhost:8080"}/api/v1`;

export const newPhone = () => `09${String(randomInt(10 ** 8)).padStart(8, "0")}`;

export async function register(page: Page, { name = "Trần Thu Hà", deposit = true } = {}) {
  const phone = newPhone();
  await page.goto("/register");
  await page.getByRole("button", { name: "Mở tài khoản thử ngay trên web" }).click();
  await page.getByLabel("Họ và tên").fill(name);
  await page.getByLabel("Số điện thoại").fill(phone);
  await page.getByLabel("Đặt mã PIN 6 số").fill(PIN);
  await page.getByLabel("Nhập lại mã PIN").fill(PIN);
  await page.getByRole("button", { name: "Nhận mã OTP" }).click();
  await page.getByLabel("Mã OTP").fill(/\d{6}/.exec(await page.getByText(/Mã của bạn là/).innerText())![0]);
  await page.getByRole("button", { name: "Xác nhận" }).click();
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
  return (response.status === 204 ? undefined : response.json()) as Promise<T>;
}

type Tokens = { accessToken: string };

export const newCustomer = async (fullName: string) => {
  const phone = newPhone();
  const { id } = await api<{ id: string }>("POST", "/auth/codes", { phone, purpose: "REGISTER" });
  const { code } = await api<{ code: string }>("GET", `/auth/demo-codes/${id}`);
  const { proof } = await api<{ proof: string }>("POST", `/auth/codes/${id}/verification`, { code });
  const { accessToken } = await api<Tokens>("POST", "/auth/register", { phoneProof: proof, fullName, pin: PIN });
  return { phone, token: accessToken };
};

/** The app of the customer: a session of its own, which can approve what the website prepared. */
export async function openApp(phone: string) {
  const { accessToken } = await api<Tokens>("POST", "/auth/login", { phone, pin: PIN, device: "iPhone", deviceId: randomUUID() });
  return {
    waiting: () => api<{ id: string }[]>("GET", "/web-orders", undefined, accessToken),
    async approve() {
      const [order] = await this.waiting();
      await api("POST", `/web-orders/${order!.id}/approval`, { pin: PIN }, accessToken);
    },
    async decline() {
      const [order] = await this.waiting();
      await api("POST", `/web-orders/${order!.id}/rejection`, undefined, accessToken);
    },
    async letBrowserIn(id?: string) {
      const asked = id ?? (await api<{ id: string }[]>("GET", "/security/web-sign-ins", undefined, accessToken))[0]!.id;
      await api("POST", `/security/web-sign-ins/${asked}/approval`, undefined, accessToken);
    },
    async usePayLater() {
      const card = `079198${randomInt(1000, 10_000)}11||Trần Thu Hà|14031998|Nữ|Hội An, Đà Nẵng|15042021`;
      await api("POST", "/profile/identity-checks", { card, front: "front", back: "back", face: "face" }, accessToken);
      await api("POST", "/pay-later/applications", { job: "Nhân viên văn phòng", income: 18_500_000, otherPayments: 0, consent: true }, accessToken);
      await api("POST", "/pay-later/activation", undefined, accessToken);
    },
    save: (bank: string, accountNo: string, nickname: string) => api("POST", "/recipients", { bank, accountNo, nickname, favourite: true, pin: PIN }, accessToken),
  };
}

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
