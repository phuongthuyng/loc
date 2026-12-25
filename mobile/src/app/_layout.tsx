import "@/lib/waiting-link";
import { BeVietnamPro_400Regular } from "@expo-google-fonts/be-vietnam-pro/400Regular";
import { BeVietnamPro_500Medium } from "@expo-google-fonts/be-vietnam-pro/500Medium";
import { BeVietnamPro_600SemiBold } from "@expo-google-fonts/be-vietnam-pro/600SemiBold";
import { BeVietnamPro_700Bold } from "@expo-google-fonts/be-vietnam-pro/700Bold";
import { useFonts } from "expo-font";
import { SplashScreen, Stack } from "expo-router";
import { useEffect } from "react";
import { AppState, View } from "react-native";
import { SWRConfig } from "swr";
import { useIdleLock } from "@/hooks/use-idle-lock";
import { SessionProvider, useSession } from "@/lib/session";
import { colors } from "@/theme";

void SplashScreen.preventAutoHideAsync();

/** SWR refreshes when a browser window is focused. On a phone that is the app coming back to the front. */
const swr = {
  isVisible: () => AppState.currentState !== "background",
  initFocus(refresh: () => void) {
    const listener = AppState.addEventListener("change", (state) => { if (state === "active") refresh(); });
    return () => listener.remove();
  },
};

export default function RootLayout() {
  const [fontsReady, fontError] = useFonts({ BeVietnamPro_400Regular, BeVietnamPro_500Medium, BeVietnamPro_600SemiBold, BeVietnamPro_700Bold });
  if (!fontsReady && !fontError) return null;
  return (
    <SWRConfig value={swr}>
      <SessionProvider><Screens /></SessionProvider>
    </SWRConfig>
  );
}

function Screens() {
  const { state } = useSession();
  const touched = useIdleLock();
  const ready = state.status !== "loading";
  useEffect(() => {
    if (ready) SplashScreen.hide();
  }, [ready]);
  if (!ready) return null;
  return (
    <View style={{ flex: 1 }} onStartShouldSetResponderCapture={() => { touched(); return false; }}>
      <Stack screenOptions={{ headerShown: false, contentStyle: { backgroundColor: colors.page } }}>
        <Stack.Protected guard={state.status === "in"}><Stack.Screen name="(app)" /></Stack.Protected>
        <Stack.Protected guard={state.status === "out"}><Stack.Screen name="(auth)" /></Stack.Protected>
      </Stack>
    </View>
  );
}
