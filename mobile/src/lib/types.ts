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
  installments: number | null;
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

export type PaySource = "WALLET" | "ACCOUNT";

export type LinkedBank = { id: string; bank: string; accountNo: string };

export type Wallet = {
  balance: Money;
  ledgerBalance: Money;
  limit: Money;
  defaultSource: PaySource | "ASK";
  banks: LinkedBank[];
};

/** The bank has not answered yet while it is PROCESSING, and nobody knows its answer while it is UNKNOWN. */
export type OrderStatus = "PROCESSING" | "UNKNOWN" | "SUCCEEDED" | "FAILED";

export type WalletMove = {
  id: string;
  kind: "FROM_ACCOUNT" | "TO_ACCOUNT" | "TO_WALLET" | "FROM_BANK" | "TO_BANK";
  money: Money;
  reference: string;
  status: OrderStatus;
  failureCode: string | null;
  bank: string | null;
  accountNo: string | null;
  toName: string | null;
  toPhone: string | null;
  note: string | null;
  createdAt: string;
};

export type Voucher = {
  code: string;
  scope: "BILL" | "PHONE_TOP_UP" | "SHOP";
  kind: "OFF" | "CASHBACK";
  title: string;
  description: string;
  source: PaySource | null;
  minPayment: Money;
  /** Either a fixed amount or a percentage of the payment, up to the highest amount. */
  amount: number | null;
  percent: number | null;
  maxAmount: number | null;
  status: "USABLE" | "USED" | "EXPIRED";
  validUntil: string;
  usedAt: string | null;
};

export type Offers = { cashback: Money; paidOn: string; vouchers: Voucher[] };

export type BillCategory = "ELECTRICITY" | "WATER" | "INTERNET" | "MOBILE" | "TUITION" | "APARTMENT" | "TICKET" | "OTHER";

export type BillProvider = { code: string; category: BillCategory; name: string };

export type Bills = { bills: Bill[]; paid: ServicePayment[] };

export type Autopay = { source: PaySource; when: "WHEN_ISSUED" | "BEFORE_DUE"; max: Money; nextOn: string | null };

export type Bill = {
  id: string;
  category: BillCategory;
  provider: string;
  providerName: string;
  customerCode: string;
  customerName: string;
  reminds: boolean;
  autopay: Autopay | null;
  period: { id: string; month: string; money: Money; used: string | null; dueOn: string; status: "DUE" | "PAYING" | "PAID" } | null;
};

export type ServicePayment = {
  id: string;
  billId: string | null;
  category: BillCategory | "PREPAID";
  providerName: string;
  customerCode: string;
  customerName: string | null;
  month: string | null;
  money: Money;
  discount: Money;
  paid: Money;
  source: PaySource;
  automatic: boolean;
  reference: string;
  status: OrderStatus;
  failureCode: string | null;
  createdAt: string;
};

export type Carrier = { code: string; name: string; prices: { money: Money; fromAccount: Money; fromWallet: Money }[] };

export type GroupMember = { id: string; name: string; me: boolean; usesLoc: boolean; left: boolean; net: Money };

export type Debt = { from: string; to: string; money: Money; waitingPaymentId: string | null; remindedAt: string | null };

export type Expense = { id: string; title: string; money: Money; paidBy: string; mine: boolean; createdAt: string; shares: { memberId: string; money: Money }[] };

export type Group = {
  id: string;
  name: string;
  inviteCode: string;
  settledAt: string | null;
  total: Money;
  paid: Money;
  share: Money;
  net: Money;
  members: GroupMember[];
  /** Who should pay whom, in as few payments as possible. */
  debts: Debt[];
  payments: { id: string; from: string; to: string; money: Money; method: "LOC" | "CASH"; status: "WAITING" | "DONE"; createdAt: string }[];
  expenses: Expense[];
};

export type Groups = { net: Money; groups: { id: string; name: string; members: number; net: Money; withName: string | null }[] };

export type GroupInvite = { name: string; total: Money; members: { id: string; name: string; usesLoc: boolean }[] };

export type GroupReceipt = { id: string; groupId: string; groupName: string; toName: string; money: Money; source: PaySource; reference: string; left: Money; createdAt: string };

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

export type PayLaterLine = { purchaseId: string; title: string; number: number; of: number; money: Money };

export type PayLaterDue = { on: string; daysLate: number; money: Money; lateFee: Money; total: Money; lines: PayLaterLine[] };

export type PayLater = {
  status: "NONE" | "REFUSED" | "OFFERED" | "ACTIVE" | "CLOSED";
  identified: boolean;
  limit: Money;
  grantedLimit: Money;
  used: Money;
  available: Money;
  billingDay: number;
  autopay: boolean;
  reminds: boolean;
  review: { monthsUsed: number; monthsNeeded: number; incomeOk: boolean; recordOk: boolean; againOn: string | null; reminds: boolean } | null;
  due: PayLaterDue | null;
  purchases: PayLaterPurchase[];
  smallestOrder: Money;
  lateFee: Money;
};

export type PayLaterPayment = { id: string; reference: string; money: Money; lateFee: Money; automatic: boolean; createdAt: string; lines: PayLaterLine[] };
