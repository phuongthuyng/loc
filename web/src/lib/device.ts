const BROWSERS = [["Edg", "Edge"], ["OPR", "Opera"], ["coc_coc_browser", "Cốc Cốc"], ["Firefox", "Firefox"], ["Chrome", "Chrome"], ["CriOS", "Chrome"], ["Safari", "Safari"]] as const;
const SYSTEMS = [["Windows", "Windows"], ["Android", "Android"], ["iPhone", "iPhone"], ["iPad", "iPad"], ["Mac OS X", "Mac"], ["Linux", "Linux"]] as const;

/** A name such as "Chrome trên Windows", by which customers recognise the browser in their list of devices. */
export function browserName(userAgent: string | null): string {
  const find = (names: readonly (readonly [string, string])[]) => names.find(([part]) => userAgent?.includes(part))?.[1];
  const system = find(SYSTEMS);
  return (find(BROWSERS) ?? "Trình duyệt") + (system ? ` trên ${system}` : "");
}
