"use client";

import { Check, Copy } from "lucide-react";
import { useState } from "react";
import { Button } from "./ui";

export function CopyButton({ text, label = "Sao chép", className }: { text: string; label?: string; className?: string }) {
  const [copied, setCopied] = useState(false);
  return (
    <Button
      variant="outline" className={className}
      onClick={async () => {
        // Browsers can refuse this. The text is next to the button, so it can still be selected by hand.
        await navigator.clipboard.writeText(text).then(() => setCopied(true), () => undefined);
        setTimeout(() => setCopied(false), 2000);
      }}
    >
      {copied ? <Check size={18} aria-hidden /> : <Copy size={18} aria-hidden />} <span aria-live="polite">{copied ? "Đã sao chép" : label}</span>
    </Button>
  );
}
