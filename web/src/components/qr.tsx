"use client";

import QRCode from "qrcode";
import { useMemo } from "react";
import { Mark } from "./brand";

/** High error correction leaves room for the logo in the middle. */
export function Qr({ content, label = "Mã VietQR", className }: { content: string; label?: string; className?: string }) {
  const { size, path } = useMemo(() => {
    const { modules } = QRCode.create(content, { errorCorrectionLevel: "H" });
    let d = "";
    for (let y = 0; y < modules.size; y++) for (let x = 0; x < modules.size; x++) if (modules.get(y, x)) d += `M${x} ${y}h1v1h-1z`;
    return { size: modules.size, path: d };
  }, [content]);
  return (
    <div className={`relative bg-white ${className ?? ""}`}>
      <svg viewBox={`0 0 ${size} ${size}`} role="img" aria-label={label} shapeRendering="crispEdges" className="block w-full fill-on-accent">
        <path d={path} />
      </svg>
      <span className="absolute inset-0 m-auto grid size-[18%] place-items-center rounded-[22%] bg-brand ring-4 ring-white">
        <Mark onBrand className="size-3/4" />
      </span>
    </div>
  );
}

export async function downloadQr(content: string, name: string) {
  const link = document.createElement("a");
  link.href = await QRCode.toDataURL(content, { errorCorrectionLevel: "H", width: 1024, margin: 4 });
  link.download = name;
  link.click();
}
