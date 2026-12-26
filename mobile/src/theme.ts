export const colors = {
  page: "#f5f6f8", surface: "#ffffff", subtle: "#eceef2", line: "#dde0e7", lineStrong: "#c2c7d2",
  ink: "#141824", ink2: "#4e5567", ink3: "#646b7d",
  brand: "#2b3c94", brandStrong: "#18235c", brandSoft: "#eef1fb", onBrandMuted: "#b9c5ec",
  accent: "#cfe75e", accentSoft: "#edf7c2", onAccent: "#101840",
  positive: "#117343", positiveSoft: "#ddf3e6",
  negative: "#b92a20", negativeSoft: "#fce4e2",
  warning: "#805300", warningSoft: "#fdf0d2",
} as const;

export type Color = keyof typeof colors;

export const radius = { sm: 8, md: 12, lg: 16, xl: 24 } as const;

/** One family per weight: Android ignores fontWeight for fonts that are loaded at run time. */
export const fonts = {
  regular: "BeVietnamPro_400Regular", medium: "BeVietnamPro_500Medium", semibold: "BeVietnamPro_600SemiBold", bold: "BeVietnamPro_700Bold",
} as const;
