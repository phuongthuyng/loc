import { Tabs } from "expo-router/js-tabs";
import { TabBar } from "@/components/tab-bar";

export default function TabsLayout() {
  return (
    <Tabs tabBar={({ state, navigateToTab }) => <TabBar active={state.routes[state.index]!.name} onOpen={(name) => navigateToTab(state.routes.find((route) => route.name === name)!.key)} />} screenOptions={{ headerShown: false }}>
      <Tabs.Screen name="index" />
      <Tabs.Screen name="transactions" />
      <Tabs.Screen name="spending" />
      <Tabs.Screen name="account" />
    </Tabs>
  );
}
