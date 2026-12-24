const LEAF_TOP = "M34 6V20C34 25.8348 31.6821 31.4305 27.5563 35.5564C23.4305 39.6822 17.8348 42 12 42V28C12 22.1652 14.3179 16.5695 18.4437 12.4437C22.5695 8.31785 28.1652 6 34 6Z";
const LEAF_BOTTOM = "M34 36H54C54 41.8348 51.6822 47.4306 47.5564 51.5564C43.4305 55.6822 37.8348 58 32 58H12C12 52.1652 14.3179 46.5694 18.4437 42.4436C22.5695 38.3178 28.1652 36 34 36Z";

export function Mark({ onBrand, className }: { onBrand?: boolean; className?: string }) {
  return (
    <svg viewBox="0 0 64 64" aria-hidden className={className}>
      <path d={LEAF_TOP} className="fill-accent" />
      <path d={LEAF_BOTTOM} className={onBrand ? "fill-white" : "fill-brand"} />
    </svg>
  );
}

export function Logo({ onBrand }: { onBrand?: boolean }) {
  return (
    <span className={`inline-flex items-center gap-2 text-[28px] leading-9 font-bold tracking-tight ${onBrand ? "text-white" : "text-ink"}`}>
      <Mark onBrand={onBrand} className="size-9" />
      Lộc
    </span>
  );
}

/** The two leaves of the logo as a large pattern. The place around it decides how they are cut. */
export function Leaves({ accent, className }: { accent?: boolean; className: string }) {
  return (
    <svg viewBox="12 6 42 52" aria-hidden className={`pointer-events-none absolute ${className}`}>
      <path d={LEAF_TOP} className={accent ? "fill-accent" : "fill-brand-strong"} />
      <path d={LEAF_BOTTOM} className="fill-brand-strong" />
    </svg>
  );
}
