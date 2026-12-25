import { usePreventScreenCapture } from "expo-screen-capture";

export function HideFromScreenshots() {
  usePreventScreenCapture();
  return null;
}
