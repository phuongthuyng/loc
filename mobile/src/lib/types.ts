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
  | "CARD_PAYMENT" | "CARD_REFUND" | "SAVINGS_DEPOSIT" | "JAR_MOVE";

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
  source: "TRANSFER" | "SHOP_PAYMENT" | "CARD_PAYMENT";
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

export type JarMove = { id: string; kind: "DEPOSIT" | "MONTHLY" | "ROUND_UP" | "WITHDRAWAL"; money: Money; createdAt: string };

export type OpenSession = { id: string; device: string | null; current: boolean; lastUsedAt: string };

export type Recipient = { id: string; bank: string; accountNo: string; name: string; nickname: string | null; favourite: boolean; createdAt: string };

export type RecipientDetail = { recipient: Recipient; changes: { action: "ADDED" | "CHANGED"; device: string | null; createdAt: string }[] };

export type NewsCategory = "MONEY" | "SECURITY" | "BUDGET" | "CREDIT" | "BILL" | "SAVINGS" | "OFFER" | "GROUP";

export type News = { id: string; category: NewsCategory; title: string; body: string | null; link: string | null; createdAt: string; read: boolean };

export type SignIn = {
  id: string;
  deviceName: string | null;
  ipAddress: string | null;
  outcome: "OK" | "WRONG_PIN" | "REFUSED";
  newDevice: boolean;
  answer: "MINE" | "NOT_MINE" | null;
  createdAt: string;
};

export type WebSignIn = { id: string; browser: string | null; ipAddress: string | null; createdAt: string; expiresAt: string };

/** Prepared on the website. Only this app can approve it. */
export type WebOrder = {
  id: string;
  kind: "TRANSFER" | "PAYMENT";
  browser: string | null;
  toBank: string | null;
  toAccountNo: string | null;
  toName: string;
  note: string | null;
  orderCode: string | null;
  money: Money;
  status: "WAITING" | "APPROVED" | "DECLINED" | "CANCELLED" | "EXPIRED";
  transferId: string | null;
  createdAt: string;
};

export type IdentityReason = "CARD_UNREADABLE" | "FACE_UNSURE" | "WATCHLISTED" | "CARD_IN_USE" | "CARD_EXPIRING" | "NAME_DIFFERS" | "ASKED_AGAIN";

export type IdentityCheck = {
  id: string;
  reference: string;
  status: "APPROVED" | "IN_REVIEW" | "RETAKE" | "REJECTED";
  reason: IdentityReason | null;
  fullName: string | null;
  birthDate: string | null;
  cardNumber: string | null;
  address: string | null;
  cardExpiresOn: string | null;
  note: string | null;
  answerBy: string | null;
  createdAt: string;
};

export type Profile = {
  fullName: string;
  phone: string;
  birthDate: string | null;
  cardNumber: string | null;
  email: string | null;
  address: string | null;
  verified: boolean;
  check: IdentityCheck | null;
};
