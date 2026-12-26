import { vnd } from "./format";
import type { Approval, ApprovalStatus, Dispute, DisputeStatus, IdentityReason, JournalEntry, MerchantStatus, ReconciliationItem, Resolution, Role, SettlementStatus, Task, TransferStatus } from "./types";

export const BANKS: Record<string, string> = {
  LOC: "Lộc",
  VCB: "Vietcombank",
  TCB: "Techcombank",
  MB: "MB Bank",
  BIDV: "BIDV",
  CTG: "VietinBank",
  VBA: "Agribank",
  ACB: "ACB",
  VPB: "VPBank",
  TPB: "TPBank",
  STB: "Sacombank",
  VIB: "VIB",
};

export const bankName = (code: string) => BANKS[code] ?? code;

export type Tone = "positive" | "warning" | "negative" | "neutral";
export type Label = { text: string; tone: Tone };

export const ROLES: Record<Role, string> = {
  ADMIN: "Quản trị cao nhất",
  OPERATIONS: "Vận hành",
  APPLICATION_REVIEWER: "Duyệt hồ sơ",
  FRAUD_ANALYST: "Chống gian lận",
  ACCOUNTANT: "Kế toán",
  SUPPORT: "Hỗ trợ",
};

export const TRANSFER_STATUS: Record<TransferStatus, Label> = {
  CREATED: { text: "Đã tạo", tone: "warning" },
  PROCESSING: { text: "Đang xử lý", tone: "warning" },
  PENDING: { text: "Chờ ngân hàng", tone: "warning" },
  UNKNOWN: { text: "Chưa rõ kết quả", tone: "warning" },
  SUCCEEDED: { text: "Thành công", tone: "positive" },
  FAILED: { text: "Thất bại", tone: "negative" },
  REVERSED: { text: "Đã hoàn tác", tone: "neutral" },
};

export const MERCHANT_STATUS: Record<MerchantStatus, Label> = {
  PENDING_REVIEW: { text: "Chờ duyệt", tone: "warning" },
  CHANGES_REQUESTED: { text: "Chờ bổ sung", tone: "warning" },
  REJECTED: { text: "Bị từ chối", tone: "negative" },
  ACTIVE: { text: "Đang hoạt động", tone: "positive" },
  SUSPENDED: { text: "Tạm khoá", tone: "negative" },
};

export const MISSING: Record<string, string> = {
  taxCode: "Thiếu mã số thuế",
  representative: "Thiếu người đại diện",
  payoutAccount: "Thiếu tài khoản nhận tiền",
  payoutAccountName: "Tên tài khoản nhận khác người đại diện",
};

export const SETTLEMENT_STATUS: Record<SettlementStatus, Label> = {
  CALCULATED: { text: "Chờ duyệt", tone: "warning" },
  HELD: { text: "Đang giữ", tone: "warning" },
  APPROVED: { text: "Đã duyệt", tone: "warning" },
  PROCESSING: { text: "Đang chuyển", tone: "warning" },
  UNKNOWN: { text: "Chưa rõ kết quả", tone: "warning" },
  RETRYING: { text: "Đang gửi lại", tone: "warning" },
  PAID: { text: "Đã trả", tone: "positive" },
  FAILED: { text: "Thất bại", tone: "negative" },
  CANCELLED: { text: "Đã huỷ", tone: "neutral" },
};

export const DISPUTE_REASONS: Record<Dispute["reason"], string> = {
  WRONG_RECEIVER: "Chuyển nhầm người",
  NOT_ME: "Không phải tôi chuyển",
  NOT_RECEIVED: "Người nhận chưa thấy tiền",
  OTHER: "Lý do khác",
};

export const DISPUTE_STATUS: Record<DisputeStatus, Label> = {
  OPEN: { text: "Chưa ai nhận", tone: "warning" },
  UNDER_REVIEW: { text: "Đang xem xét", tone: "warning" },
  EVIDENCE_REQUIRED: { text: "Chờ khách bổ sung", tone: "neutral" },
  WAITING_APPROVAL: { text: "Chờ duyệt", tone: "warning" },
  RESOLVED: { text: "Đã trả lời", tone: "positive" },
  CLOSED: { text: "Đã đóng", tone: "neutral" },
};

export const APPROVAL_STATUS: Record<ApprovalStatus, Label> = {
  PENDING: { text: "Chờ duyệt", tone: "warning" },
  APPROVED: { text: "Đã duyệt", tone: "positive" },
  REJECTED: { text: "Từ chối", tone: "negative" },
  WITHDRAWN: { text: "Đã rút", tone: "neutral" },
};

export const ITEM_RESULT: Record<ReconciliationItem["result"], string> = {
  LEDGER_ONLY: "Lộc đã ghi, sao kê không có",
  BANK_ONLY: "Sao kê có, Lộc không có lệnh khớp",
  AMOUNT_DIFFERS: "Hai bên ghi số tiền khác nhau",
  NO_ANSWER: "Ngân hàng chưa trả lời sau 24 giờ",
};

export const RESOLUTIONS: Record<Resolution, { name: string; text: string }> = {
  BOOK_DIFFERENCE: { name: "Ghi khoản lệch vào tài khoản chờ xử lý", text: "Tin theo sao kê. Khoản lệch nằm ở tài khoản riêng cho tới khi làm rõ." },
  REVERSE: { name: "Hoàn tác giao dịch", text: "Ghi bút toán đảo và trả tiền lại cho người chuyển." },
  MARK_FAILED: { name: "Báo thất bại, trả lại tiền giữ", text: "Dùng khi chắc chắn ngân hàng chưa hề chuyển." },
};

/** What the API accepts for an open item. */
export function resolutionsFor(item: ReconciliationItem): Resolution[] {
  if (item.result === "NO_ANSWER") return ["MARK_FAILED"];
  return item.result === "LEDGER_ONLY" && item.referenceType === "TRANSACTION" ? ["REVERSE", "BOOK_DIFFERENCE"] : ["BOOK_DIFFERENCE"];
}

export const IDENTITY_REASON: Record<IdentityReason, string> = {
  CARD_UNREADABLE: "Ảnh CCCD không đọc được",
  FACE_UNSURE: "Khuôn mặt chưa khớp rõ",
  WATCHLISTED: "Trùng danh sách cảnh báo",
  CARD_IN_USE: "CCCD đã có tài khoản khác",
  CARD_EXPIRING: "CCCD sắp hết hạn",
  NAME_DIFFERS: "Tên khác tên tài khoản",
  ASKED_AGAIN: "Lộc yêu cầu định danh lại",
};

export const IDENTITY_STATUS: Record<string, Label> = {
  VERIFIED: { text: "Đã định danh", tone: "positive" },
  IN_REVIEW: { text: "Chờ duyệt", tone: "warning" },
  RETAKE: { text: "Cần chụp lại", tone: "warning" },
  REJECTED: { text: "Bị từ chối", tone: "negative" },
  NONE: { text: "Chưa định danh", tone: "neutral" },
};

export const TASKS: Record<Task, { text: string; group: string; href: string }> = {
  CUSTOMER_REVIEW: { text: "khách hàng chờ duyệt hồ sơ", group: "Duyệt hồ sơ", href: "/reviews/customers" },
  MERCHANT_REVIEW: { text: "cửa hàng chờ duyệt hồ sơ", group: "Duyệt hồ sơ", href: "/reviews/shops" },
  DISPUTE: { text: "yêu cầu tra soát chưa có kết luận", group: "Tra soát", href: "/disputes" },
  RECONCILIATION: { text: "dòng lệch với sao kê", group: "Đối soát", href: "/reconciliation" },
  PAYOUT: { text: "kỳ tiền về đang giữ hoặc thất bại", group: "Cửa hàng", href: "/merchants/payouts" },
  APPROVAL: { text: "yêu cầu chờ người thứ hai", group: "Chờ duyệt", href: "/approvals" },
};

export const ACCOUNTS: Record<string, string> = {
  CUSTOMER_MAIN: "Tài khoản khách",
  CUSTOMER_SAVINGS: "Tiết kiệm của khách",
  CUSTOMER_JARS: "Hũ của khách",
  CUSTOMER_WALLET: "Ví Lộc của khách",
  CUSTOMER_LOAN: "Khách nợ trả sau",
  MERCHANT_WALLET: "Ví cửa hàng",
  CARD_PAYABLE: "Phải trả mạng thẻ",
  CUSTOMER_PAYABLE: "Phải trả người mua",
  FEE_REVENUE: "Doanh thu phí",
  INTEREST_EXPENSE: "Chi phí lãi",
  REWARD_EXPENSE: "Chi phí ưu đãi",
  BANK_RECEIVABLE: "Phải thu ngân hàng",
  BANK_PAYABLE: "Phải trả ngân hàng",
  BANK_CASH: "Tiền tại ngân hàng",
  SUSPENSE: "Chờ xử lý",
};

export const REFERENCES: Record<string, string> = {
  TRANSACTION: "Chuyển tiền",
  WALLET_MOVE: "Tiền vào hoặc ra Ví Lộc",
  WALLET_TOP_UP: "Nạp ví từ ngân hàng",
  WALLET_WITHDRAWAL: "Rút ví về ngân hàng",
  SERVICE_PAYMENT: "Trả hoá đơn, nạp điện thoại",
  CASHBACK: "Tiền hoàn",
  GROUP_PAYMENT: "Trả tiền nhóm",
  PAY_LATER_PAYMENT: "Trả kỳ trả sau",
  DEPOSIT: "Nạp tiền",
  PAYMENT_ATTEMPT: "Thanh toán đơn hàng",
  REFUND: "Hoàn tiền đơn hàng",
  SETTLEMENT: "Trả tiền cửa hàng",
  ADJUSTMENT: "Điều chỉnh cửa hàng",
  RECONCILIATION_ITEM: "Xử lý lệch",
  CARD_PAYMENT: "Thanh toán thẻ",
  CARD_REFUND: "Hoàn tiền thẻ",
  SAVINGS_DEPOSIT: "Sổ tiết kiệm",
  JAR_MOVE: "Hũ tiết kiệm",
};

const PURPOSES: Record<string, string> = {
  REVERSAL: "Hoàn tác",
  CLEARING: "Đối soát",
  CORRECTION: "Xử lý lệch",
  SAVINGS_INTEREST: "Trả lãi",
};

export function entryTitle({ purpose, referenceType }: Pick<JournalEntry, "purpose" | "referenceType">): string {
  const name = REFERENCES[referenceType] ?? referenceType;
  return PURPOSES[purpose] ? `${PURPOSES[purpose]}: ${name}` : name;
}

const ACTIONS: Record<string, (details: Record<string, string>) => string> = {
  TRANSFER_REVERSAL: (d) => `Hoàn tác ${d.transfer}`,
  SETTLEMENT_PAYOUT: (d) => `Trả tiền ${d.name}`,
  SETTLEMENT_ADJUSTMENT: (d) => `Điều chỉnh tiền ${d.name}`,
  RECONCILIATION_FIX: (d) => `Xử lý lệch ${d.reference}`,
  MERCHANT_SUSPENSION: (d) => `Tạm khoá ${d.name}`,
  MERCHANT_REACTIVATION: (d) => `Mở lại ${d.name}`,
  STAFF_INVITE: (d) => `Mời ${d.name ?? d.email}`,
  STAFF_ROLE_CHANGE: (d) => `Đổi vai trò ${d.name ?? ""}`.trim(),
};

export const approvalTitle = (approval: Approval) => ACTIONS[approval.action]?.(approval.details) ?? approval.action;

/** The amount of money a request is about, if it is about money. */
export function approvalAmount({ action, details }: Approval): string | null {
  if (action === "RECONCILIATION_FIX") return vnd((details.ledgerAmount !== "null" ? details.ledgerAmount : details.providerAmount) ?? 0);
  return details.amount ? vnd(details.amount) : null;
}

export function approvalFacts({ action, details: d }: Approval): [string, string][] {
  const amount = (value?: string) => (!value || value === "null" ? "Không có" : vnd(value));
  switch (action) {
    case "TRANSFER_REVERSAL":
      return [["Giao dịch gốc", d.transfer!], ...(d.amount ? [["Số tiền", vnd(d.amount)] as [string, string]] : [])];
    case "SETTLEMENT_PAYOUT":
      return [["Cửa hàng", d.name!], ["Số tiền", vnd(d.amount!)], ["Tài khoản nhận", `${bankName(d.bank!)} ${d.accountNo}`], ["Tên tài khoản", d.accountName!]];
    case "SETTLEMENT_ADJUSTMENT":
      return [["Cửa hàng", d.name!], ["Số tiền", vnd(d.amount!)], ["Hướng", Number(d.amount) > 0 ? "Trả thêm cho cửa hàng" : "Thu lại từ cửa hàng"]];
    case "RECONCILIATION_FIX":
      return [
        ["Lệnh", d.reference!], ["Nguyên nhân", ITEM_RESULT[d.result as ReconciliationItem["result"]]], ["Lộc ghi nhận", amount(d.ledgerAmount)],
        ["Sao kê", amount(d.providerAmount)], ["Cách xử lý", RESOLUTIONS[d.resolution as Resolution].name],
      ];
    case "STAFF_INVITE":
      return [["Email", d.email!], ["Vai trò", ROLES[d.role as Role]]];
    case "STAFF_ROLE_CHANGE":
      return [["Vai trò hiện tại", ROLES[d.from as Role]], ["Vai trò mới", ROLES[d.to as Role]]];
    default:
      return [["Cửa hàng", d.name ?? ""]];
  }
}

const AUDIT: Record<string, string> = {
  SIGNED_IN: "Đăng nhập",
  SIGN_IN_FAILED: "Đăng nhập sai",
  ACCESS_DENIED: "Bị từ chối quyền",
  CUSTOMER_VIEWED: "Xem hồ sơ khách",
  IDENTITY_PHOTO_VIEWED: "Mở ảnh giấy tờ",
  IDENTITY_APPROVED: "Duyệt định danh",
  IDENTITY_REJECTED: "Từ chối định danh",
  IDENTITY_RETAKE: "Yêu cầu chụp lại giấy tờ",
  IDENTITY_ASKED_AGAIN: "Yêu cầu định danh lại",
  ASKED_BANK: "Hỏi lại ngân hàng",
  RECONCILIATION_NOTE: "Ghi chú dòng lệch",
  STAFF_LOCKED: "Khoá nhân viên",
  STAFF_ACTIVATED: "Nhân viên bắt đầu dùng",
  MERCHANT_ACTIVE: "Duyệt hoặc mở lại cửa hàng",
  MERCHANT_CHANGES_REQUESTED: "Yêu cầu bổ sung hồ sơ",
  MERCHANT_REJECTED: "Từ chối cửa hàng",
  MERCHANT_SUSPENDED: "Tạm khoá cửa hàng",
  SETTLEMENT_HELD: "Giữ tiền về",
  SETTLEMENT_CANCELLED: "Huỷ kỳ tiền về",
  DISPUTE_UNDER_REVIEW: "Nhận tra soát",
  DISPUTE_EVIDENCE_REQUIRED: "Hỏi thêm khách",
  DISPUTE_WAITING_APPROVAL: "Đề nghị hoàn tác",
  DISPUTE_RESOLVED: "Từ chối tra soát",
  PAYOUT_ACCOUNT_CHANGED: "Đổi tài khoản nhận tiền",
  MEMBER_ADDED: "Thêm người vào cửa hàng",
  MEMBER_REMOVED: "Xoá người khỏi cửa hàng",
};

const DECISIONS: Record<string, string> = { REQUESTED: "Gửi yêu cầu", APPROVED: "Duyệt", REJECTED: "Từ chối", WITHDRAWN: "Rút" };
const SUBJECTS: Record<string, string> = {
  TRANSFER_REVERSAL: "hoàn tác giao dịch",
  SETTLEMENT_PAYOUT: "trả tiền cửa hàng",
  SETTLEMENT_ADJUSTMENT: "điều chỉnh tiền cửa hàng",
  RECONCILIATION_FIX: "xử lý lệch",
  MERCHANT_SUSPENSION: "tạm khoá cửa hàng",
  MERCHANT_REACTIVATION: "mở lại cửa hàng",
  STAFF_INVITE: "mời nhân viên",
  STAFF_ROLE_CHANGE: "đổi vai trò",
};

export function auditAction(action: string): string {
  const known = AUDIT[action];
  if (known) return known;
  const [, decision, subject] = /^(REQUESTED|APPROVED|REJECTED|WITHDRAWN)_(.+)$/.exec(action) ?? [];
  return decision && SUBJECTS[subject!] ? `${DECISIONS[decision]} ${SUBJECTS[subject!]}` : action;
}

const both = (...subjects: string[]) => subjects.flatMap((subject) => Object.keys(DECISIONS).map((decision) => `${decision}_${subject}`));

export const AUDIT_GROUPS = {
  ALL: [],
  PRIVATE: ["CUSTOMER_VIEWED", "IDENTITY_PHOTO_VIEWED"],
  MONEY: [...both("TRANSFER_REVERSAL", "SETTLEMENT_PAYOUT", "SETTLEMENT_ADJUSTMENT", "RECONCILIATION_FIX"), "SETTLEMENT_HELD", "SETTLEMENT_CANCELLED"],
  ROLES: [...both("STAFF_INVITE", "STAFF_ROLE_CHANGE"), "STAFF_LOCKED", "STAFF_ACTIVATED"],
  DENIED: ["ACCESS_DENIED", "SIGN_IN_FAILED"],
};

export const TARGETS: Record<string, string> = {
  CUSTOMER: "Khách hàng",
  MERCHANT: "Cửa hàng",
  STAFF: "Nhân viên",
  PERMISSION: "Quyền",
  TRANSACTION: "Giao dịch",
  DISPUTE: "Tra soát",
  SETTLEMENT: "Tiền về cửa hàng",
  RECONCILIATION_ITEM: "Dòng lệch",
};

/** Texts the system writes into a dispute by itself. */
const SYSTEM_TEXTS: Record<string, string> = {
  "An employee is looking into it": "Nhân viên đã nhận xử lý",
  "An employee is looking into it again": "Yêu cầu hoàn tác không được duyệt, xem xét lại",
  "A second employee is checking the answer": "Đã đề nghị hoàn tác, chờ người thứ hai duyệt",
  "The transfer was reversed": "Đã hoàn tác giao dịch",
  "No evidence came within 7 days": "Khách không bổ sung trong 7 ngày",
  "Closed after 7 days": "Tự đóng sau 7 ngày",
  "Agreed with the answer": "Đồng ý với kết luận",
};

export const disputeText = (text: string) => SYSTEM_TEXTS[text] ?? text;

export const disputeCode = (dispute: Pick<Dispute, "id">) => `TS ${dispute.id.slice(0, 8).toUpperCase()}`;
