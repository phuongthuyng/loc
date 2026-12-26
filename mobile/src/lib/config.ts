import Constants from "expo-constants";
import { Platform } from "react-native";

/** Where the website is, for links that people without the app can open. */
export const WEB_URL = process.env.EXPO_PUBLIC_WEB_URL ?? "http://localhost:3000";

/**
 * A release needs EXPO_PUBLIC_API_URL. During development the development server passes /api on to the backend, so a phone
 * on the same Wi-Fi reaches it without opening the port of the backend to the network.
 */
export const API_URL = `${process.env.EXPO_PUBLIC_API_URL ?? (Platform.OS === "web" ? "" : `http://${Constants.expoConfig?.hostUri}`)}/api/v1`;
