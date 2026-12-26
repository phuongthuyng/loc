import { expect, test } from "@playwright/test";
import { api, newCustomer } from "./helpers";

type Group = { id: string; inviteCode: string; members: { id: string; me: boolean }[] };

test("shows the expenses of a group to friends without an account", async ({ page }) => {
  const { token } = await newCustomer("Nguyễn Minh Anh");
  const group = await api<Group>("POST", "/groups", { name: "Đà Lạt", people: [{ name: "Lê Quốc Tuấn" }] }, token);
  await api("POST", `/groups/${group.id}/expenses`, { title: "Lẩu gà lá é", amount: 880_000, paidBy: group.members.find((m) => m.me)!.id, among: group.members.map((m) => m.id) }, token);

  await page.goto(`/groups/join/${group.inviteCode}`);
  await expect(page.getByRole("heading", { name: "Nhóm Đà Lạt" })).toBeVisible();
  await expect(page.getByText("Lẩu gà lá é")).toBeVisible();
  await expect(page.getByText("440.000đ")).toBeVisible();
});

test("says so when the link of a group is wrong", async ({ page }) => {
  await page.goto(`/groups/join/${"0".repeat(32)}`);
  await expect(page.getByRole("alert").filter({ hasText: /\S/ })).toBeVisible();
});
