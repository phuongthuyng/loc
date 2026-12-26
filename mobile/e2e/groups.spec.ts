import { expect, test } from "@playwright/test";
import { api, confirmPin, field, newCustomer, PIN, press, pressButton, register, text } from "./helpers";

type Group = { id: string; inviteCode: string; members: { id: string; name: string; me: boolean }[] };

test("splits a trip, reminds a friend and settles the group", async ({ page }) => {
  const friend = await newCustomer("Nguyễn Minh Anh");
  await register(page);
  await pressButton(page, "Chia tiền");
  await pressButton(page, "Tạo nhóm mới");
  await field(page, "Tên nhóm").fill("Đà Lạt");
  await field(page, "Số điện thoại hoặc tên").fill(friend.phone);
  await expect(text(page, "Nguyễn Minh Anh, đang dùng Lộc")).toBeVisible();
  await pressButton(page, "Thêm người này");
  await field(page, "Số điện thoại hoặc tên").fill("Lê Quốc Tuấn");
  await pressButton(page, "Thêm người này");
  await pressButton(page, "Tạo nhóm 3 người");

  await expect(text(page, "Chưa có khoản chi")).toBeVisible();
  await pressButton(page, "Thêm khoản chi");
  await field(page, "Khoản chi").fill("Lẩu gà lá é");
  await field(page, "Số tiền").fill("900000");
  await expect(text(page, "300.000đ")).toHaveCount(3);
  await pressButton(page, "Lưu và báo cho nhóm");
  await expect(page.getByLabel("Phần của bạn")).toHaveText("600.000đ");
  await expect(text(page, "Minh Anh nợ bạn")).toBeVisible();
  await pressButton(page, "Nhắc cả nhóm");
  await expect(text(page, "Đã nhắc Minh Anh")).toBeVisible();

  const { groups } = await api<{ groups: Group[] }>("GET", "/groups", undefined, friend.token);
  const group = await api<Group>("GET", `/groups/${groups[0]!.id}`, undefined, friend.token);
  const me = group.members.find((m) => m.name === "Trần Thu Hà")!;
  await api("POST", `/groups/${group.id}/cash`, { to: me.id, amount: 300_000 }, friend.token);

  await pressButton(page, "Tất toán");
  await pressButton(page, /Minh Anh trả bạn/);
  await pressButton(page, "Đã nhận tiền mặt");
  await expect(text(page, "Đã trả", { exact: true })).toBeVisible();
  await pressButton(page, "Đã nhận đủ, tất toán nhóm");
  await page.getByRole("button", { name: "Đã nhận đủ", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Nhóm Đà Lạt đã tất toán" })).toBeVisible();
});

test("opens the link of a group and pays the debt in it", async ({ page }) => {
  const friend = await newCustomer("Nguyễn Minh Anh");
  const group = await api<Group>("POST", "/groups", { name: "Tiền nhà", people: [{ name: "Hà" }] }, friend.token);
  await api("POST", `/groups/${group.id}/expenses`, { title: "Tiền điện", amount: 500_000, paidBy: group.members.find((m) => m.me)!.id, among: group.members.map((m) => m.id) }, friend.token);
  await register(page);

  await page.goto(`/groups/join/${group.inviteCode}`);
  await press(page, PIN);
  await page.getByRole("radio", { name: "Hà", exact: true }).click();
  await pressButton(page, "Vào nhóm");
  await pressButton(page, /Bạn nợ Minh Anh/);
  await pressButton(page, "Trả Minh Anh 250.000đ");
  await confirmPin(page);
  await expect(page.getByRole("heading", { name: "Đã trả Nguyễn Minh Anh" })).toBeVisible();
  await pressButton(page, "Về nhóm");
  await expect(text(page, "Không ai nợ ai")).toBeVisible();
});
