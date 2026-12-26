import type { Money } from "./money";

export type Account = {
  accountNo: string;
  ownerName: string;
  ledgerBalance: Money;
  reservedBalance: Money;
  availableBalance: Money;
};

export type ReferenceType =
  | "TRANSACTION" | "DEPOSIT" | "PAYMENT_ATTEMPT" | "REFUND" | "SETTLEMENT" | "ADJUSTMENT" | "RECONCILIATION_ITEM"
  | "CARD_PAYMENT" | "CARD_REFUND" | "SAVINGS_DEPOSIT" | "JAR_MOVE"
  | "WALLET_MOVE" | "WALLET_TOP_UP" | "WALLET_WITHDRAWAL" | "SERVICE_PAYMENT" | "CASHBACK" | "GROUP_PAYMENT" | "PAY_LATER_PAYMENT";

export type StatementLine = {
  id: number;
  referenceType: ReferenceType;
  referenceId: string;
  side: "DEBIT" | "CREDIT";
  money: Money;
  createdAt: string;
};

export type TransferStatus = "CREATED" | "PROCESSING" | "PENDING" | "UNKNOWN" | "SUCCEEDED" | "FAILED" | "REVERSED";

export type Transfer = {
  id: string;
  reference: string;
  status: TransferStatus;
  toBank: string;
  toAccountNo: string;
  toName: string;
  note: string | null;
  money: Money;
  failureCode: string | null;
  createdAt: string;
};

export type Category =
  | "FOOD" | "SHOPPING" | "BILLS" | "TRANSPORT" | "HEALTH" | "ENTERTAINMENT" | "OTHER" | "TRANSFER" | "CASH";

export type Entry = {
  id: string;
  source: "TRANSFER" | "SHOP_PAYMENT" | "CARD_PAYMENT" | "WALLET_TRANSFER" | "SERVICE_PAYMENT" | "GROUP_PAYMENT";
  sourceId: string;
  direction: "IN" | "OUT";
  counterparty: string;
  money: Money;
  /** Null for money that came in. */
  category: Category | null;
  happenedAt: string;
};

export type Report = {
  month: string;
  income: Money;
  spent: Money;
  budget: Money | null;
  left: Money | null;
  categories: { category: Category; spent: Money; budget: Money | null; state: "NO_BUDGET" | "OK" | "NEAR" | "OVER" }[];
  transfers: Money;
  cash: Money;
  history: { month: string; spent: Money }[];
};

export type Channel = "ONLINE" | "STORE" | "ATM";

export type Card = {
  id: string;
  last4: string;
  holderName: string;
  expiry: string;
  status: "ACTIVE" | "FROZEN" | "CANCELLED";
  rules: Record<Channel, { enabled: boolean; dailyLimit: Money }>;
  hasPin: boolean;
  createdAt: string;
};

export type CardSecrets = { number: string; expiry: string; securityCode: string; holderName: string };

export type CardChange = { action: string; detail: string | null; createdAt: string };

export type CardPayment = {
  id: string;
  merchantName: string;
  channel: Channel;
  status: "AUTHORIZED" | "CAPTURED" | "RELEASED" | "DECLINED";
  declineReason: string | null;
  money: Money;
  refunded: Money;
  createdAt: string;
};

export type Rate = { termMonths: number; rate: number };

export type Quote = { principal: Money; termMonths: number; rate: number; maturesOn: string; interest: Money; total: Money };

export type Deposit = {
  id: string;
  principal: Money;
  termMonths: number;
  rate: number;
  openedOn: string;
  maturesOn: string;
  daysLeft: number;
  renews: boolean;
  status: "OPEN" | "PAID_OUT" | "RENEWED" | "CLOSED_EARLY";
  interest: Money;
  interestAtMaturity: Money;
  closedOn: string | null;
};

export type Jar = {
  id: string;
  name: string;
  target: Money;
  targetDate: string | null;
  balance: Money;
  percent: number;
  monthlyAmount: Money | null;
  monthlyDay: number | null;
  nextDepositOn: string | null;
  fullOn: string | null;
  roundUp: boolean;
  status: "OPEN" | "CLOSED";
};

export type Dispute = {
  id: string;
  transferId: string;
  reason: "WRONG_RECEIVER" | "NOT_ME" | "NOT_RECEIVED" | "OTHER";
  status: "OPEN" | "UNDER_REVIEW" | "EVIDENCE_REQUIRED" | "WAITING_APPROVAL" | "RESOLVED" | "CLOSED";
  outcome?: "REVERSED" | "REJECTED";
  dueAt?: string;
  createdAt: string;
  messages?: { author: "CUSTOMER" | "STAFF" | "SYSTEM"; status: string; text: string; createdAt: string }[];
};

/** The published shop API writes amounts as plain numbers. */
export type Payment = {
  id: string;
  shopName: string;
  orderId: string;
  amount: number;
  description: string | null;
  status: "PENDING" | "SUCCEEDED" | "EXPIRED";
  expiresAt: string;
  returnUrl: string | null;
  lastAttempt: PaymentAttempt | null;
};

export type PaymentAttempt = {
  number: number;
  method: "VIETQR" | "LOC";
  status: "PROCESSING" | "UNKNOWN" | "SUCCEEDED" | "FAILED";
  reference: string;
  qrContent: string | null;
  failureCode: string | null;
};

export type ShopRole = "OWNER" | "MANAGER" | "ACCOUNTANT" | "STAFF";

export type Shop = {
  id: string;
  name: string;
  website: string | null;
  taxCode: string | null;
  representative: string | null;
  role: ShopRole;
  status: "PENDING_REVIEW" | "CHANGES_REQUESTED" | "REJECTED" | "ACTIVE" | "SUSPENDED";
  reviewNote: string | null;
  feeRate: number;
  payoutAccount: { bank: string; accountNo: string; name: string } | null;
  walletBalance: Money;
  availableBalance: Money;
};

export type ShopMember = { id: string; name: string; phone: string; role: ShopRole; joinedAt: string };

export type Refund = {
  id: string;
  reference: string;
  amount: number;
  reason: string | null;
  status: PaymentAttempt["status"];
  failureCode: string | null;
  createdAt: string;
};

/** A payment as the shop sees it. */
export type Order = {
  id: string;
  orderId: string;
  amount: number;
  description: string | null;
  status: Payment["status"];
  feeAmount: number | null;
  refundableAmount: number;
  checkoutUrl: string;
  expiresAt: string;
  paidAt: string | null;
  createdAt: string;
  lastAttempt: PaymentAttempt | null;
  refunds: Refund[];
};

export type Sales = {
  days: { date: string; amount: number; orders: number }[];
  methods: { method: PaymentAttempt["method"]; amount: number }[];
  createdToday: number;
};

export type Settlement = {
  id: string;
  periodDate: string;
  status: "CALCULATED" | "HELD" | "APPROVED" | "PROCESSING" | "UNKNOWN" | "RETRYING" | "PAID" | "FAILED" | "CANCELLED";
  reference: string;
  gross: number;
  fee: number;
  refund: number;
  adjustment: number;
  net: number;
  toBank?: string;
  toAccountNo?: string;
  paidAt?: string;
};

export type SettlementItem = {
  sourceType: "PAYMENT" | "REFUND" | "ADJUSTMENT";
  orderCode: string | null;
  reason: string | null;
  amount: number;
  fee: number;
};

export type UpcomingSettlement = Pick<Settlement, "gross" | "fee" | "refund" | "adjustment" | "net"> & { waitingForStatement: number };

export type ApiKey = {
  id: string;
  hint: string;
  status: "ACTIVE" | "EXPIRED" | "REVOKED";
  createdAt: string;
  lastUsedAt: string | null;
  expiresAt: string;
};

export type Webhook = { url: string; enabled: boolean; failingSince?: string; secret?: string };

export type WebhookMessage = {
  id: string;
  event: string;
  body: string;
  status: "PENDING" | "RETRYING" | "DELIVERED" | "EXHAUSTED";
  createdAt: string;
  nextAttemptAt: string;
  deliveries: { attemptNo: number; responseCode: number | null; error: string | null; durationMs: number; createdAt: string }[];
};

export type Recipient = { id: string; bank: string; accountNo: string; name: string; nickname: string | null; favourite: boolean };

export type News = { id: string; category: string; title: string; body: string | null; link: string | null; createdAt: string; read: boolean };

export type OpenSession = { id: string; device: string | null; lastUsedAt: string; current: boolean };

export type SignIn = {
  id: string;
  deviceName: string | null;
  ipAddress: string | null;
  outcome: "OK" | "WRONG_PIN" | "REFUSED";
  newDevice: boolean;
  answer: "MINE" | "NOT_MINE" | null;
  createdAt: string;
};

/** Prepared here, approved in the app. */
export type WebOrder = {
  id: string;
  kind: "TRANSFER" | "PAYMENT";
  toBank: string | null;
  toAccountNo: string | null;
  toName: string;
  note: string | null;
  installments: number | null;
  money: Money;
  status: "WAITING" | "APPROVED" | "DECLINED" | "CANCELLED" | "EXPIRED";
  transferId: string | null;
  expiresAt: string;
};

/** What anyone with the link of a group may see. */
export type GroupInvite = {
  name: string;
  total: Money;
  members: { id: string; name: string; usesLoc: boolean }[];
  expenses: { id: string; title: string; money: Money; paidBy: string; createdAt: string; shares: { memberId: string; money: Money }[] }[];
  debts: { from: string; to: string; money: Money; waitingPaymentId: string | null }[];
};

export type PayLaterPlan = { installments: 1 | 3 | 6; fee: Money; total: Money; parts: { number: number; dueOn: string; money: Money }[] };

export type PayLaterPurchase = {
  id: string;
  title: string;
  shopName: string;
  price: Money;
  /** With the fees. */
  total: Money;
  reference: string;
  createdAt: string;
  installments: { number: number; dueOn: string; money: Money; lateFee: Money; status: "DUE" | "LATE" | "PAID" | "CANCELLED" }[];
};

export type PayLater = { status: "NONE" | "REFUSED" | "OFFERED" | "ACTIVE" | "CLOSED"; available: Money; smallestOrder: Money; lateFee: Money };
