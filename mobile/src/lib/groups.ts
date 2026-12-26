import { givenName } from "./format";
import { toNumber, vnd } from "./money";
import type { Group } from "./types";

/** The words "bạn" and a name both stand at the start and in the middle of sentences. */
export function nameIn(group: Pick<Group, "members">, id: string) {
  const member = group.members.find((m) => m.id === id);
  return member?.me ? "bạn" : (member?.name ?? "");
}

export const upperFirst = (text: string) => text.charAt(0).toUpperCase() + text.slice(1);

export const myId = (group: Group) => group.members.find((m) => m.me)!.id;

/** The customer comes first. */
export const present = (group: Group) => group.members.filter((m) => !m.left).sort((a, b) => Number(b.me) - Number(a.me));

/** The same split as in the backend: the first people pay one đồng more when it does not divide evenly. */
export function equally(amount: number, people: string[]): Record<string, number> {
  const each = Math.floor(amount / (people.length || 1));
  const rest = people.length ? amount % people.length : 0;
  return Object.fromEntries(people.map((id, i) => [id, each + (i < rest ? 1 : 0)]));
}

/** What everybody still owes me and I still owe. */
export function mine(group: Group) {
  const me = myId(group);
  return { owedToMe: group.debts.filter((d) => d.to === me), iOwe: group.debts.filter((d) => d.from === me) };
}

export const isEven = (group: Group) => !group.debts.length && group.expenses.length > 0;

/** "Đã nhắc Minh Anh và Quốc Tuấn" */
export function listNames(names: string[]) {
  const short = names.map(shortName);
  return short.length < 2 ? (short[0] ?? "") : `${short.slice(0, -1).join(", ")} và ${short.at(-1)}`;
}

/** Friends call each other by the last two words: Nguyễn Minh Anh is Minh Anh. */
export const shortName = (name: string) => name.trim().split(/\s+/).slice(-2).join(" ") || givenName(name);

export function netText(net: number, withName: string | null, members: number) {
  const people = `${members} người`;
  if (net === 0) return `Không ai nợ ai, ${people}`;
  if (net > 0) return `Bạn được nhận, ${people}`;
  return withName ? `Bạn nợ ${shortName(withName)}, ${people}` : `Bạn đang nợ, ${people}`;
}

export const signed = (amount: number) => (amount > 0 ? `+${vnd(amount)}` : vnd(amount));

export const net = (group: Pick<Group, "net">) => toNumber(group.net);
