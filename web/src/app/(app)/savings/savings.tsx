"use client";

import { useState } from "react";
import { columns, PageTitle, stack } from "@/components/shell";
import { AmountField, Badge, Button, Checkbox, Dialog, Empty, Facts, Loading, Panel, PinDialog, Problem, Select, useAction } from "@/components/ui";
import { bank, reloadAll, useBank } from "@/lib/api";
import { date } from "@/lib/format";
import { percent, toNumber, vnd } from "@/lib/money";
import type { Deposit, Quote, Rate } from "@/lib/types";
import { useMoneyRequest } from "@/lib/use-money-request";
import { useAccount } from "@/lib/use-statement";
import { Jars } from "./jars";

const LOWEST = 100_000;
const HIGHEST = 10_000_000_000;

const CLOSED: Record<Exclude<Deposit["status"], "OPEN">, string> = { PAID_OUT: "Đã trả về tài khoản", RENEWED: "Đã gửi tiếp", CLOSED_EARLY: "Tất toán trước hạn" };

export function Savings() {
  const { data: deposits, error } = useBank<Deposit[]>("/savings");
  const { data: rates } = useBank<Rate[]>("/savings/rates");
  const [opening, setOpening] = useState(false);
  const open = deposits?.filter((d) => d.status === "OPEN") ?? [];
  const closed = deposits?.filter((d) => d.status !== "OPEN") ?? [];
  return (
    <>
      <PageTitle>Tiết kiệm</PageTitle>
      <div className={columns}>
        <div className={stack}>
          <Problem error={error} />
          {!deposits && !error && <Loading />}
          {deposits && !open.length && <Panel title="Sổ của tôi"><Empty>Chưa có sổ nào. Gửi từ {vnd(LOWEST)}, lãi được giữ nguyên tới ngày đến hạn.</Empty></Panel>}
          {open.map((d) => <DepositPanel key={d.id} deposit={d} />)}
          <Jars />
          {closed.length > 0 && (
            <Panel title="Sổ đã đóng">
              <Facts items={closed.map((d) => [`${d.termMonths} tháng, ${vnd(toNumber(d.principal))}`, `${CLOSED[d.status as keyof typeof CLOSED]}, lãi ${vnd(toNumber(d.interest))}`] as const)} />
            </Panel>
          )}
        </div>
        <Panel title="Lãi suất hôm nay">
          {rates ? <Facts items={rates.map((r) => [`${r.termMonths} tháng`, `${percent(Number(r.rate))}/năm`] as const)} /> : <Loading rows={4} />}
          <Button className="mt-4 w-full" disabled={!rates} onClick={() => setOpening(true)}>Mở sổ</Button>
        </Panel>
      </div>
      {opening && rates && <OpenDialog rates={rates} onClose={() => setOpening(false)} />}
    </>
  );
}

function DepositPanel({ deposit: d }: { deposit: Deposit }) {
  const [closing, setClosing] = useState(false);
  const { error, run } = useAction();
  const interest = toNumber(d.interestAtMaturity);
  return (
    <Panel title={`Sổ ${d.termMonths} tháng`} action={<Badge tone="positive">Đang gửi</Badge>}>
      <Facts items={[
        ["Tiền gốc", vnd(toNumber(d.principal))],
        ["Lãi suất", `${percent(Number(d.rate))}/năm`],
        ["Đến hạn", `${date(d.maturesOn)}, còn ${d.daysLeft} ngày`],
        ["Lãi khi đến hạn", vnd(interest)],
        ["Nhận khi đến hạn", vnd(toNumber(d.principal) + interest)],
      ]} />
      <div className="mt-2 flex flex-wrap items-center justify-between gap-3">
        <Checkbox label="Đến hạn thì tự gửi tiếp gốc và lãi" checked={d.renews} onChange={(renews) => run(async () => {
          await bank(`/savings/${d.id}/renewal`, { method: "PUT", body: { renews } });
          await reloadAll();
        })} />
        <Button variant="outline" onClick={() => setClosing(true)}>Tất toán</Button>
      </div>
      <Problem error={error} />
      {closing && (
        <PinDialog
          title="Tất toán trước hạn?" action="Tất toán" danger onClose={() => setClosing(false)}
          text={<>Rút trước {date(d.maturesOn)} thì chỉ được lãi 0,1%/năm cho những ngày đã gửi, thay vì {vnd(interest)}.</>}
          onSubmit={async (pin) => { await bank(`/savings/${d.id}/closure`, { method: "POST", body: { pin } }); await reloadAll(); }}
        />
      )}
    </Panel>
  );
}

function OpenDialog({ rates, onClose }: { rates: Rate[]; onClose: () => void }) {
  const send = useMoneyRequest();
  const { data: account } = useAccount();
  const [amount, setAmount] = useState(0);
  const [term, setTerm] = useState(String(rates.at(-1)?.termMonths ?? 12));
  const [renews, setRenews] = useState(true);
  const [asking, setAsking] = useState(false);
  const valid = amount >= LOWEST && amount <= HIGHEST;
  const short = !!account && amount > toNumber(account.availableBalance);
  const { data: quote } = useBank<Quote>(valid ? `/savings/quote?amount=${amount}&termMonths=${term}` : null, { keepPreviousData: false });

  if (asking && quote) {
    return (
      <PinDialog
        title="Xác nhận mở sổ" action={`Gửi ${vnd(amount)}`} onClose={onClose}
        text={<Facts items={[["Kỳ hạn", `${term} tháng`], ["Đến hạn", date(quote.maturesOn)], ["Nhận khi đến hạn", vnd(toNumber(quote.total))]]} />}
        onSubmit={async (pin) => { await send("/savings", { amount, termMonths: Number(term), renews, pin }); onClose(); }}
      />
    );
  }
  return (
    <Dialog title="Mở sổ tiết kiệm" onClose={onClose}>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); setAsking(true); }}>
        <AmountField label="Số tiền gửi" value={amount} onChange={setAmount} hint={`Từ ${vnd(LOWEST)}`} />
        <Select label="Kỳ hạn" value={term} onChange={setTerm} options={rates.map((r) => [String(r.termMonths), `${r.termMonths} tháng, ${percent(Number(r.rate))}/năm`])} />
        <Checkbox label="Đến hạn thì tự gửi tiếp gốc và lãi" checked={renews} onChange={setRenews} />
        <Facts items={[
          ["Dùng được", vnd(toNumber(account?.availableBalance))],
          ["Đến hạn", quote ? date(quote.maturesOn) : "…"],
          ["Lãi", quote ? vnd(toNumber(quote.interest)) : "…"],
        ]} />
        {short && <p className="text-sm text-negative">Số dư không đủ.</p>}
        <Button type="submit" className="w-full" disabled={!quote || short}>Tiếp tục</Button>
      </form>
    </Dialog>
  );
}
