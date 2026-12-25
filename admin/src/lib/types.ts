export type Role = "SUPPORT" | "OPERATIONS" | "APPLICATION_REVIEWER" | "FRAUD_ANALYST" | "ACCOUNTANT" | "ADMIN";

export type Permission =
  | "VIEW_TRANSACTIONS" | "VIEW_LEDGER" | "VIEW_RECONCILIATION" | "VIEW_MERCHANTS" | "VIEW_SETTLEMENTS" | "VIEW_STAFF" | "VIEW_AUDIT"
  | "REVIEW_MERCHANTS" | "SUSPEND_MERCHANTS" | "HANDLE_DISPUTES" | "RECONCILE" | "MANAGE_SETTLEMENTS" | "HOLD_SETTLEMENTS"
  | "MANAGE_STAFF" | "APPROVE";

export type Me = { id: string; email: string; fullName: string; role: Role; permissions: Permission[] };

export type Money = { amount: string; currency: string };

export type Overview = {
  transfers: { today: number; yesterday: number; succeeded: number; failed: number; open: number; perTwoHours: number[] };
  health: { accountsOff: number | null; ledgerCheckedAt: string | null; unsentEvents: number; unanswered: number; failingWebhooks: number };
  waiting: { task: Task; count: number; since: string }[];
};
export type Task = "MERCHANT_REVIEW" | "DISPUTE" | "RECONCILIATION" | "PAYOUT" | "APPROVAL";

export type CustomerLine = { id: string; fullName: string; maskedPhone: string; status: string; createdAt: string };
export type CustomerDetail = {
  customer: {
    id: string; fullName: string; phone: string; accountNo: string; kycStatus: string; status: string; pinLockedUntil: string | null;
    balance: number; reserved: number; openDisputes: number; createdAt: string;
  };
  shops: { id: string; name: string; role: string; status: MerchantStatus }[];
};

export type MerchantStatus = "PENDING_REVIEW" | "CHANGES_REQUESTED" | "REJECTED" | "ACTIVE" | "SUSPENDED";
export type Merchant = {
  id: string; name: string; website: string | null; status: MerchantStatus; taxCode: string | null; representative: string | null;
  payoutAccount: { bank: string; accountNo: string; name: string } | null; missing: string[]; reviewNote: string | null;
  feeRate: number; createdAt: string;
};
export type FailedWebhook = {
  id: string; merchantName: string; url: string; event: string; status: "RETRYING" | "EXHAUSTED"; attemptCount: number;
  nextAttemptAt: string; createdAt: string; responseCode: number | null; error: string | null;
};

export type TransferStatus = "CREATED" | "PROCESSING" | "PENDING" | "UNKNOWN" | "SUCCEEDED" | "FAILED" | "REVERSED";
export type TransferLine = {
  id: string; reference: string; type: "INTERNAL_TRANSFER" | "BANK_TRANSFER"; status: TransferStatus; userId: string; userName: string;
  toBank: string; toAccountNo: string; toName: string; amount: number; checkCount: number; createdAt: string;
};
export type TransferDetail = {
  transfer: {
    id: string; reference: string; status: TransferStatus; toBank: string; toAccountNo: string; toName: string; note: string | null;
    money: Money; failureCode: string | null; createdAt: string;
  };
  userId: string;
  userName: string;
  history: { fromStatus: TransferStatus | null; toStatus: TransferStatus; reason: string | null; source: string; createdAt: string }[];
  entries: { entryId: string; purpose: string; account: string; side: Side; money: Money; createdAt: string }[];
};

export type Side = "DEBIT" | "CREDIT";
export type JournalEntry = {
  id: string; referenceType: string; reference: string | null; purpose: string; reversalOf: string | null; createdAt: string;
  lines: { account: string; side: Side; amount: number }[];
};
export type JournalDay = { date: string; debit: number; credit: number; entryCount: number; entries: JournalEntry[] };

export type DisputeStatus = "OPEN" | "UNDER_REVIEW" | "EVIDENCE_REQUIRED" | "WAITING_APPROVAL" | "RESOLVED" | "CLOSED";
export type Dispute = {
  id: string; reason: "WRONG_RECEIVER" | "NOT_ME" | "NOT_RECEIVED" | "OTHER"; status: DisputeStatus; outcome: "REVERSED" | "REJECTED" | null;
  assignedTo: string | null; assignedToName: string | null; userId: string; userName: string; transferReference: string;
  transferStatus: TransferStatus; internal: boolean; toBank: string; toAccountNo: string; toName: string; amount: number;
  dueAt: string | null; createdAt: string; updatedAt: string;
};
export type DisputeMessage = { author: "CUSTOMER" | "STAFF" | "SYSTEM"; status: DisputeStatus; text: string; createdAt: string };

export type ApprovalStatus = "PENDING" | "APPROVED" | "REJECTED" | "WITHDRAWN";
export type Approval = {
  id: string; action: string; targetId: string; details: Record<string, string>; reason: string; status: ApprovalStatus;
  requestedBy: string; requestedByName: string; decidedByName: string | null; decisionNote: string | null;
  createdAt: string; decidedAt: string | null;
};

export type SettlementStatus =
  | "CALCULATED" | "HELD" | "APPROVED" | "PROCESSING" | "UNKNOWN" | "RETRYING" | "PAID" | "FAILED" | "CANCELLED";
export type Settlement = {
  id: string; merchantId: string; merchantName: string; periodDate: string; status: SettlementStatus; reference: string;
  gross: number; fee: number; refund: number; adjustment: number; net: number; toBank?: string; toAccountNo?: string;
  failureCode?: string; paidAt?: string;
};
export type SettlementDetail = {
  settlement: Settlement;
  items: { sourceType: "PAYMENT" | "REFUND" | "ADJUSTMENT"; orderCode: string | null; reason: string | null; amount: number; fee: number }[];
  history: { toStatus: SettlementStatus; reason: string | null; staffName: string | null; createdAt: string }[];
};

export type Run = {
  id: string; runDate: string; status: "RUNNING" | "COMPLETED" | "FAILED"; matchedCount: number; mismatchCount: number; accountsOff: number;
  finishedAt: string | null;
};
export type Resolution = "BOOK_DIFFERENCE" | "REVERSE" | "MARK_FAILED";
export type ReconciliationItem = {
  id: string; referenceType: string | null; reference: string; direction: "IN" | "OUT"; ledgerAmount: number | null;
  providerAmount: number | null; result: "LEDGER_ONLY" | "BANK_ONLY" | "AMOUNT_DIFFERS" | "NO_ANSWER"; note: string | null; createdAt: string;
};

export type AuditLine = {
  id: number; actorType: "STAFF" | "CUSTOMER" | "SYSTEM"; actorName: string | null; role: Role | null; action: string; targetType: string;
  targetId: string | null; reason: string | null; before: Record<string, unknown> | null; after: Record<string, unknown> | null;
  ip: string | null; correlationId: string | null; createdAt: string;
};

export type Member = {
  id: string; email: string; fullName: string; role: Role; status: "INVITED" | "ACTIVE" | "LOCKED"; lastSignInAt: string | null;
};
