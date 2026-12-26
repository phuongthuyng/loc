import type { Metadata } from "next";
import { NewsList } from "./news-list";

export const metadata: Metadata = { title: "Thông báo" };

export default function Page() {
  return <NewsList />;
}
