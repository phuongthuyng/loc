import * as LocalAuthentication from "expo-local-authentication";
import { Platform } from "react-native";

const { AuthenticationType } = LocalAuthentication;

/** What the phone calls its sensor, or null when it has none or nobody is enrolled. */
export async function biometricName(): Promise<string | null> {
  if (Platform.OS === "web" || !(await LocalAuthentication.isEnrolledAsync())) return null;
  const types = await LocalAuthentication.supportedAuthenticationTypesAsync();
  return types.includes(AuthenticationType.FACIAL_RECOGNITION) ? "khuôn mặt" : "vân tay";
}

export async function askBiometrics(reason: string) {
  const { success } = await LocalAuthentication.authenticateAsync({
    promptMessage: reason, cancelLabel: "Dùng mã PIN", disableDeviceFallback: true, biometricsSecurityLevel: "strong",
  });
  return success;
}
