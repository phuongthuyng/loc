import { createHmac, randomInt, randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { expect, type Browser, type Page } from "@playwright/test";

const API = `${process.env.E2E_API_URL ?? "http://localhost:8080"}/api/v1`;
const PIN = "246810";

export async function api<T>(method: string, path: string, body?: unknown, token?: string): Promise<T> {
  const response = await fetch(API + path, {
    method,
    headers: { "Content-Type": "application/json", "Idempotency-Key": randomUUID(), ...(token && { Authorization: `Bearer ${token}` }) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`${method} ${path}: ${response.status} ${await response.text()}`);
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

async function phoneProof(phone: string) {
  const { id } = await api<{ id: string }>("POST", "/auth/codes", { phone, purpose: "REGISTER" });
  const { code } = await api<{ code: string }>("GET", `/auth/demo-codes/${id}`);
  return (await api<{ proof: string }>("POST", `/auth/codes/${id}/verification`, { code })).proof;
}

/** Somebody whose face matches the card only by 82%, so an employee has to look. */
export async function newIdentityCheck(fullName: string) {
  const phone = `09${String(randomInt(10 ** 8)).padStart(8, "0")}`;
  const pixel = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";
  const card = `079198${String(randomInt(10 ** 4)).padStart(4, "0")}82||${fullName}|14031998|Nữ|Hội An, Đà Nẵng|15042021`;
  await api("POST", "/auth/identity-checks", { phoneProof: await phoneProof(phone), photos: { card, front: pixel, back: pixel, face: pixel } });
}

export async function newCustomer(fullName: string, deposit = 0) {
  const phone = `09${String(randomInt(10 ** 8)).padStart(8, "0")}`;
  const { accessToken: token } = await api<{ accessToken: string }>("POST", "/auth/register", { phoneProof: await phoneProof(phone), fullName, pin: PIN });
  if (deposit) await api("POST", "/demo/deposits", { amount: deposit }, token);
  const { accountNo } = await api<{ accountNo: string }>("GET", "/accounts/me", undefined, token);
  return { phone, token, accountNo };
}

export type Transfer = { id: string; reference: string; status: string };

export const transfer = (token: string, toBank: string, toAccountNo: string, toName: string, amount: number) =>
  api<Transfer>("POST", "/transfers", { toBank, toAccountNo, toName, amount, currency: "VND", note: "Tien hang", pin: PIN }, token);

export async function newShop(name: string, payoutName?: string) {
  const { token } = await newCustomer("Nguyễn Thị Mây");
  const { id } = await api<{ id: string }>("POST", "/merchants", { name, taxCode: "0318000215", representative: "Nguyễn Thị Mây" }, token);
  if (payoutName) await api("PUT", `/merchants/${id}/payout-account`, { bank: "VCB", accountNo: "00123477", name: payoutName, pin: PIN }, token);
  return id;
}

const staffPassword = () => /^LOC_DEMO_STAFF_PASSWORD=(.+)$/m.exec(readFileSync("../.env", "utf8"))![1]!.trim();

/** Signs a demo employee in through the form. A code works once, so a used one means waiting for the next. */
export async function signIn(browser: Browser, name: string): Promise<Page> {
  const page = await (await browser.newContext()).newPage();
  const signedIn = page.getByRole("heading", { name: "Tổng quan" });
  await expect(async () => {
    await page.goto("/");
    await expect(signedIn.or(page.getByLabel("Email công việc"))).toBeVisible();
    if (await signedIn.isVisible()) return;
    await page.getByText("Bản dùng thử").click();
    await page.getByRole("button", { name }).click({ timeout: 3000 });
    await expect(page.getByLabel("Mã xác thực 6 số")).toHaveValue(/^\d{6}$/);
    await page.getByLabel("Mật khẩu").fill(staffPassword());
    await page.getByRole("button", { name: "Đăng nhập", exact: true }).click();
    await expect(signedIn).toBeVisible({ timeout: 10_000 });
  }).toPass({ timeout: 80_000, intervals: [31_000] });
  return page;
}

export const go = (page: Page, name: string) => page.getByRole("navigation", { name: "Chính" }).getByRole("link", { name }).click();

/** What an authenticator app shows for a secret. */
export function authenticatorCode(secret: string, now = Date.now()) {
  const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  const bits = [...secret].map((letter) => alphabet.indexOf(letter).toString(2).padStart(5, "0")).join("");
  const key = Buffer.from(bits.match(/.{8}/g)!.map((byte) => parseInt(byte, 2)));
  const counter = Buffer.alloc(8);
  counter.writeBigUInt64BE(BigInt(Math.floor(now / 30_000)));
  const hash = createHmac("sha1", key).update(counter).digest();
  const value = hash.readUInt32BE(hash.at(-1)! & 15) & 0x7fffffff;
  return String(value % 10 ** 6).padStart(6, "0");
}
