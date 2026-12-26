import type { Metadata } from "next";
import { GroupView } from "./group-view";

export const metadata: Metadata = { title: "Chia tiền nhóm", robots: { index: false } };

export default async function Page({ params }: { params: Promise<{ code: string }> }) {
  return <GroupView code={(await params).code} />;
}
