"use client";

import { Calendar, QrCode, Wallet, type LucideIcon } from "lucide-react";
import { useState, type ReactNode } from "react";
import { Logo } from "@/components/brand";
import { Qr } from "@/components/qr";
import { ResultHead } from "@/components/result";
import { clock, TimeLeft, useSecondsLeft } from "@/components/time-left";
import { Avatar, Button, ButtonLink, Facts, Loading, Notice, Problem, useAction } from "@/components/ui";
import { ApiError, bank, reloadAll, useBank } from "@/lib/api";
import { date, dateTime, initials, phone } from "@/lib/format";
import { FAILURES } from "@/lib/labels";
import { toNumber, vnd } from "@/lib/money";
import { isRunning, METHODS } from "@/lib/orders";
import type { PayLater, PayLaterPlan, PayLaterPurchase, Payment, PaymentAttempt, WebOrder } from "@/lib/types";
import { useMoneyRequest } from "@/lib/use-money-request";
import { useAccount } from "@/lib/use-statement";

type Method = PaymentAttempt["method"] | "LATER";

/** Smaller orders are not worth a loan. The backend checks it again. */
const SMALLEST_LOAN = 200_000;

export function Checkout({ id, signedIn }: { id: string; signedIn: boolean }) {
  const { data: payment, error } = useBank<Payment>(`/payments/${encodeURIComponent(id)}`, {
    refreshInterval: (latest) => (latest?.status !== "PENDING" ? 0 : isRunning(latest.lastAttempt?.status) ? 1500 : 10_000),
  });
  if (!payment) {
    return (
      <main className="mx-auto max-w-md px-5 py-16">
        <div className="mb-8 text-center"><Logo /></div>
        {!error ? <Loading /> : error.status === 404 || error.status === 400
          ? <ResultHead kind="failed" title="Không có yêu cầu thanh toán này">Kiểm tra lại đường link cửa hàng đã gửi.</ResultHead>
          : <Problem error={error} />}
      </main>
    );
  }
  return (
    <div className="grid min-h-dvh max-lg:content-start lg:grid-cols-[5fr_7fr]">
      <section aria-label="Đơn hàng" className="flex flex-col gap-6 bg-page p-5 sm:p-8 lg:p-16 lg:pr-12">
        <div className="flex items-center gap-3">
          <Avatar text={initials(payment.shopName)} tone="solid" />
          <div className="min-w-0"><p className="font-semibold break-words">{payment.shopName}</p><p className="text-sm break-all text-ink-2">Đơn hàng {payment.orderId}</p></div>
        </div>
        <div>
          <p className="text-sm text-ink-2">Cần thanh toán</p>
          <h1 className="text-h1 font-bold tracking-tight tabular-nums sm:text-display">{vnd(payment.amount)}</h1>
          {payment.description && <p className="mt-2 text-sm break-words text-ink-2">{payment.description}</p>}
        </div>
        <p className="mt-auto flex items-center gap-3 text-sm text-ink-2 max-lg:hidden">Thanh toán an toàn qua <Logo /></p>
      </section>
      <main className="px-5 py-8 sm:px-8 lg:flex lg:items-center lg:px-16">
        <div className="mx-auto w-full max-w-[640px]"><Step payment={payment} signedIn={signedIn} /></div>
      </main>
      <p className="flex items-center justify-center gap-3 p-6 text-sm text-ink-2 lg:hidden">Thanh toán an toàn qua <Logo /></p>
    </div>
  );
}

function Step({ payment, signedIn }: { payment: Payment; signedIn: boolean }) {
  const attempt = payment.lastAttempt;
  const [retrying, setRetrying] = useState(0);
  const back = payment.returnUrl && <ButtonLink href={payment.returnUrl} variant="outline">Về cửa hàng</ButtonLink>;

  if (payment.status === "SUCCEEDED") {
    return signedIn && attempt?.method === "LOC" ? <Paid payment={payment} back={back} /> : <Received payment={payment} back={back} />;
  }
  if (attempt?.status === "UNKNOWN") {
    return (
      <Result actions={back} facts={[["Mã giao dịch", attempt.reference]]}>
        <ResultHead kind="unclear" title="Chưa rõ kết quả">Ngân hàng chưa trả lời. Đừng trả lại lần nữa: nếu tiền đã trừ, đơn tự được xác nhận hoặc tiền tự hoàn lại. Trang này tự cập nhật.</ResultHead>
      </Result>
    );
  }
  if (attempt?.status === "PROCESSING") {
    return attempt.qrContent
      ? <ScanCode content={attempt.qrContent} reference={attempt.reference} payment={payment} />
      : (
        <Result actions={back} facts={[["Mã giao dịch", attempt.reference]]}>
          <ResultHead kind="waiting" title="Đang chờ ngân hàng báo có">Đừng chuyển lần nữa. Trang này tự cập nhật.</ResultHead>
        </Result>
      );
  }
  if (payment.status === "EXPIRED") {
    return (
      <Result actions={back} facts={[["Mã yêu cầu", payment.id]]}>
        <ResultHead kind="failed" title="Yêu cầu thanh toán đã hết hạn">Bạn chưa bị trừ tiền. Quay lại cửa hàng để đặt lại đơn.</ResultHead>
      </Result>
    );
  }
  if (attempt?.status === "FAILED" && retrying !== attempt.number) {
    return (
      <Result actions={<><Button onClick={() => setRetrying(attempt.number)}>Chọn cách trả khác</Button>{back}</>}
        facts={[["Lần thử", String(attempt.number)], ["Hình thức", METHODS[attempt.method]]]}>
        <ResultHead kind="failed" title="Thanh toán không thành công">{FAILURES[attempt.failureCode ?? ""] ?? "Ngân hàng từ chối."} Bạn chưa bị trừ tiền.</ResultHead>
      </Result>
    );
  }
  return <Choose payment={payment} signedIn={signedIn} back={back} />;
}

type DoneProps = { payment: Payment; back: ReactNode };

const Received = ({ payment, back }: DoneProps) => (
  <Result actions={<><Button variant="outline" onClick={() => window.print()}>In hoặc lưu biên lai</Button>{back}</>}
    facts={[["Mã giao dịch", payment.lastAttempt?.reference], ["Hình thức", payment.lastAttempt && METHODS[payment.lastAttempt.method]]]}>
    <ResultHead kind="success" title={`Đã nhận ${vnd(payment.amount)}`}>{payment.shopName} đã được báo và đang chuẩn bị đơn.</ResultHead>
  </Result>
);

/** Only the customer who bought on credit learns how, the shop does not. */
function Paid({ payment, back }: DoneProps) {
  const { data: purchase, isLoading } = useBank<PayLaterPurchase>(`/payments/${encodeURIComponent(payment.id)}/pay-later`, { shouldRetryOnError: false });
  if (isLoading) return <Loading />;
  if (!purchase) return <Received payment={payment} back={back} />;
  const [first] = purchase.installments;
  const count = purchase.installments.length;
  return (
    <Result actions={<>{payment.returnUrl && <ButtonLink href={payment.returnUrl}>Về cửa hàng</ButtonLink>}<Button variant="outline" onClick={() => window.print()}>Tải biên lai</Button></>}
      facts={[["Mã giao dịch", purchase.reference], ["Thời gian", dateTime(purchase.createdAt)], ["Hình thức", `Trả sau, ${count === 1 ? "trả một lần" : `${count} kỳ`}, tổng ${vnd(toNumber(purchase.total))}`]]}>
      <ResultHead kind="success" title="Đã mua bằng Trả sau">{`${payment.shopName} đang chuẩn bị đơn. ${count === 1 ? "Khoản" : "Kỳ đầu"} ${vnd(toNumber(first!.money))} đến hạn ngày ${date(first!.dueOn)}.`}</ResultHead>
    </Result>
  );
}

function Result({ children, facts, actions }: { children: ReactNode; facts: [string, ReactNode][]; actions: ReactNode }) {
  return (
    <>
      {children}
      <div className="rounded-lg border border-line px-5 py-2"><Facts items={facts} /></div>
      <div className="no-print mt-6 flex flex-wrap justify-center gap-3">{actions}</div>
    </>
  );
}

function ScanCode({ content, reference, payment }: { content: string; reference: string; payment: Payment }) {
  return (
    <>
      <div className="mb-5 flex items-center justify-between gap-4"><h2 className="text-h3 font-semibold">Quét mã để trả</h2><TimeLeft until={payment.expiresAt} /></div>
      <div className="grid items-center gap-6 rounded-lg bg-brand-soft p-6 sm:grid-cols-[264px_1fr]">
        <Qr content={content} className="w-full rounded-lg p-4 max-sm:mx-auto max-sm:max-w-[264px]" />
        <div className="space-y-3 text-sm">
          <p className="font-semibold">Mở app ngân hàng và quét mã</p>
          <p className="text-ink-2">Số tiền và nội dung đã điền sẵn. Đừng sửa nội dung để đơn được xác nhận ngay.</p>
          <p className="rounded-md bg-white p-3"><span className="block text-caption text-ink-3">Nội dung</span><span className="font-semibold break-all">{reference}</span></p>
          <p role="status" className="text-ink-2">Đang chờ bạn chuyển tiền</p>
        </div>
      </div>
    </>
  );
}

function Choose({ payment, signedIn, back }: { payment: Payment; signedIn: boolean; back: ReactNode }) {
  const [method, setMethod] = useState<Method>("VIETQR");
  const [installments, setInstallments] = useState<number>(3);
  const [order, setOrder] = useState<WebOrder | null>(null);
  const { data: payLater } = useBank<PayLater>(signedIn ? "/pay-later" : null);
  const lending = payLater?.status === "ACTIVE";
  const { data: plans } = useBank<PayLaterPlan[]>(lending ? `/pay-later/plans?amount=${payment.amount}` : null);
  const send = useMoneyRequest();
  const { busy, error, run } = useAction();
  const { data: account, error: accountError } = useAccount(signedIn);
  const login = !signedIn || accountError?.status === 401;
  const short = !!account && toNumber(account.availableBalance) < payment.amount;

  const ask = () => run(async () => setOrder(await bank<WebOrder>("/web-orders/payments", { method: "POST", body: { paymentId: payment.id, installments: method === "LATER" ? installments : null } })));
  const pay = () => run(async () => {
    try {
      await send(`/payments/${payment.id}/attempts`, { method: "VIETQR" });
    } catch (reason) {
      // Someone paid or started a try in another window. The page reloads and shows that instead.
      if (reason instanceof ApiError && ["payment_paid", "payment_expired", "attempt_in_progress"].includes(reason.code)) return;
      throw reason;
    }
  });

  const loanTooSmall = !!payLater && toNumber(payLater.available) < payment.amount;
  const inApp = method !== "VIETQR";
  if (order) return <AskPhone key={order.id} started={order} from={order.installments ? null : account?.accountNo ?? ""} busy={busy} error={error} onAgain={ask} onOther={() => setOrder(null)} />;
  return (
    <form onSubmit={(e) => { e.preventDefault(); void (inApp ? ask() : pay()); }}>
      <div className="mb-5 flex items-center justify-between gap-4"><h2 className="text-h3 font-semibold">Chọn cách thanh toán</h2><TimeLeft until={payment.expiresAt} /></div>
      <div role="radiogroup" aria-label="Cách thanh toán" className="space-y-4">
        <Option Icon={QrCode} name="Quét mã VietQR" text="Mọi app ngân hàng và ví điện tử" checked={method === "VIETQR"} onSelect={() => setMethod("VIETQR")}>
          <p className="text-sm text-ink-2">Mã chỉ dùng cho đơn này. Đây là bản thử, nên một ngân hàng giả lập sẽ tự trả ngay sau khi mã hiện ra.</p>
        </Option>
        {payment.amount >= SMALLEST_LOAN && (
          <Option Icon={Calendar} name="Trả sau với Lộc" text="Trả hết ở kỳ đầu không mất phí, hoặc chia 3 kỳ" checked={method === "LATER"} onSelect={() => setMethod("LATER")}>
            {login ? <ButtonLink href={`/login?next=${encodeURIComponent(`/pay/${payment.id}`)}`}>Đăng nhập để mua trả sau</ButtonLink>
              : payLater && !lending ? <Notice>Mở app Lộc, vào Trả sau để xét hạn mức, rồi quay lại trang này.</Notice>
              : !payLater || !plans ? <Loading />
              : loanTooSmall ? <Notice tone="warning">{`Hạn mức Trả sau còn ${vnd(toNumber(payLater.available))}, không đủ cho đơn này.`}</Notice>
              : <Plans plans={plans} value={installments} onChange={setInstallments} payLater={payLater} />}
          </Option>
        )}
        <Option Icon={Wallet} name="Tài khoản Lộc" text="Trừ tiền ngay, không mất phí" checked={method === "LOC"} onSelect={() => setMethod("LOC")}>
          {login ? <ButtonLink href={`/login?next=${encodeURIComponent(`/pay/${payment.id}`)}`}>Đăng nhập để trả</ButtonLink> : (
            <div className="space-y-3">
              <p className="text-sm text-ink-2">{account ? `${phone(account.accountNo)}, dùng được ${vnd(toNumber(account.availableBalance))}` : "Đang tải tài khoản…"}</p>
              {short ? <Notice tone="warning">Số dư không đủ để trả đơn này.</Notice> : <p className="text-sm text-ink-2">Duyệt bằng mã PIN trong app Lộc trên điện thoại.</p>}
            </div>
          )}
        </Option>
      </div>
      <div className="mt-5 grid gap-3">
        <Problem error={error} />
        {!(inApp && login) && (
          <Button type="submit" size="lg" busy={busy} disabled={method === "LOC" ? short || !account : method === "LATER" && (!plans || loanTooSmall)}>
            {method === "LOC" ? `Trả ${vnd(payment.amount)}` : method === "LATER" ? "Xác nhận trong app Lộc" : "Tạo mã QR"}
          </Button>
        )}
        {back}
      </div>
    </form>
  );
}

const WEB_PLANS = [1, 3];

function Plans({ plans, value, onChange, payLater }: { plans: PayLaterPlan[]; value: number; onChange: (installments: number) => void; payLater: PayLater }) {
  return (
    <div role="radiogroup" aria-label="Cách trả sau" className="space-y-3">
      {plans.filter((p) => WEB_PLANS.includes(p.installments)).map((plan) => {
        const each = vnd(toNumber(plan.parts[0]!.money));
        const first = date(plan.parts[0]!.dueOn);
        const checked = plan.installments === value;
        return (
          <label key={plan.installments} className={`flex cursor-pointer items-center gap-4 rounded-lg border p-3 ${checked ? "border-brand bg-brand-soft ring-1 ring-brand" : "border-line bg-white"}`}>
            <span className="flex-1">
              <span className="block text-sm font-semibold">{plan.installments === 1 ? `Trả một lần, ${each}` : `${plan.installments} kỳ, mỗi kỳ ${each}`}</span>
              <span className="block text-caption text-ink-2">{plan.installments === 1 ? `Ngày ${first}, không mất phí` : `Phí ${vnd(toNumber(plan.fee))}, tổng ${vnd(toNumber(plan.total))}. Kỳ đầu ${first}`}</span>
            </span>
            <input type="radio" name="installments" checked={checked} onChange={() => onChange(plan.installments)} className="size-5 accent-brand" />
          </label>
        );
      })}
      <p className="text-sm text-ink-2">{`Hạn mức còn dùng được ${vnd(toNumber(payLater.available))}. Trả sau là khoản vay, trễ hạn mất ${vnd(toNumber(payLater.lateFee))} mỗi kỳ và được ghi vào lịch sử tín dụng.`}</p>
    </div>
  );
}

function AskPhone({ started, from, busy, error, onAgain, onOther }: {
  started: WebOrder; from: string | null; busy: boolean; error: unknown; onAgain: () => void; onOther: () => void;
}) {
  const { data: order = started } = useBank<WebOrder>(`/web-orders/${started.id}`, {
    refreshInterval: (latest) => (!latest || latest.status === "WAITING" ? 2000 : 0),
    onSuccess: (latest) => { if (latest.status === "APPROVED") void reloadAll(); },
  });
  const left = useSecondsLeft(started.expiresAt);
  const over = ["DECLINED", "CANCELLED", "EXPIRED"].includes(order.status);
  return (
    <Result facts={[...(from === null ? [["Cách trả", order.installments === 1 ? "Trả sau, trả một lần" : `Trả sau, ${order.installments} kỳ`] as [string, string]] : [["Trừ từ", `Tài khoản Lộc ${phone(from)}`], ["Phí", "Miễn phí"]] as [string, string][]), ["Trạng thái", over ? "Chưa được duyệt" : order.status === "APPROVED" ? "Đã duyệt" : "Chờ bạn duyệt"]]}
      actions={<><Button busy={busy} onClick={onAgain}>Gửi lại yêu cầu</Button><Button variant="outline" onClick={() => { void bank(`/web-orders/${order.id}`, { method: "DELETE" }).catch(() => undefined); onOther(); }}>Chọn cách trả khác</Button></>}>
      {over
        ? <ResultHead kind="waiting" title="Đơn chưa được duyệt">Đã quá 5 phút hoặc bạn bấm từ chối trên điện thoại. Tiền chưa bị trừ.</ResultHead>
        : <ResultHead kind="phone" title="Mở app Lộc để duyệt">Kiểm tra tên cửa hàng và số tiền, rồi nhập mã PIN trên điện thoại.{left === null ? "" : ` Còn ${clock(left)}.`}</ResultHead>}
      <Problem error={error} />
    </Result>
  );
}

function Option({ Icon, name, text, checked, onSelect, children }: { Icon: LucideIcon; name: string; text: string; checked: boolean; onSelect: () => void; children: ReactNode }) {
  return (
    <div className={`rounded-lg border ${checked ? "border-brand bg-brand-soft ring-1 ring-brand" : "border-line"}`}>
      <label className="flex cursor-pointer items-center gap-4 p-4">
        <span className="grid size-11 place-items-center rounded-md bg-subtle"><Icon size={20} aria-hidden /></span>
        <span className="flex-1"><span className="block text-sm font-semibold">{name}</span><span className="block text-caption text-ink-2">{text}</span></span>
        <input type="radio" name="method" checked={checked} onChange={onSelect} className="size-5 accent-brand" />
      </label>
      {checked && <div className="px-4 pb-4">{children}</div>}
    </div>
  );
}
