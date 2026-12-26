import { WEB_URL } from "./config";
import type { Group } from "./types";

export const inviteText = (group: Pick<Group, "name" | "inviteCode">) => `Xem các khoản chi của nhóm ${group.name} trên Lộc: ${WEB_URL}/groups/join/${group.inviteCode}`;
