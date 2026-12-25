import Constants from "expo-constants";
import { Platform } from "react-native";

/**
 * A release needs EXPO_PUBLIC_API_URL. During development the development server passes /api on to the backend, so a phone
 * on the same Wi-Fi reaches it without opening the port of the backend to the network.
 */
export const API_URL = `${process.env.EXPO_PUBLIC_API_URL ?? (Platform.OS === "web" ? "" : `http://${Constants.expoConfig?.hostUri}`)}/api/v1`;
