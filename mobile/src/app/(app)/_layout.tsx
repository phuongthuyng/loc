import { Stack, useRouter } from "expo-router";
import { useEffect } from "react";
import { useApprovals } from "@/hooks/use-approvals";
import { lockLinks, unlockLinks } from "@/lib/waiting-link";
import { colors } from "@/theme";

export const unstable_settings = { initialRouteName: "(tabs)" };

export default function AppLayout() {
  const router = useRouter();
  useEffect(() => {
    const order = unlockLinks();
    if (order) router.push(`/pay/${order}`);
    return lockLinks;
  }, [router]);
  useApprovals();
  return <Stack screenOptions={{ headerShown: false, contentStyle: { backgroundColor: colors.page } }} />;
}
