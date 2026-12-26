import type { Bill, BillCategory, Category, Channel, Dispute, IdentityReason, NewsCategory, PaySource, Profile, SignIn, Transfer, TransferStatus } from "./types";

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

export const CATEGORIES: Record<Category, string> = {
  FOOD: "Ăn uống",
  SHOPPING: "Mua sắm",
  BILLS: "Hoá đơn",
  TRANSPORT: "Di chuyển",
  HEALTH: "Sức khoẻ",
  ENTERTAINMENT: "Giải trí",
  OTHER: "Khác",
  TRANSFER: "Chuyển tiền",
  CASH: "Tiền mặt",
};

export const SPENDING: Category[] = ["FOOD", "SHOPPING", "BILLS", "TRANSPORT", "HEALTH", "ENTERTAINMENT", "OTHER"];

export const CHANNELS: Record<Channel, string> = { ONLINE: "Trả trên mạng", STORE: "Quẹt ở cửa hàng", ATM: "Rút tiền tại ATM" };

export type Tone = "positive" | "warning" | "negative" | "neutral";

export const TRANSFER_STATUS: Record<TransferStatus, { text: string; tone: Tone }> = {
  CREATED: { text: "Đang xử lý", tone: "warning" },
  PROCESSING: { text: "Đang xử lý", tone: "warning" },
  PENDING: { text: "Chờ ngân hàng", tone: "warning" },
  UNKNOWN: { text: "Chưa rõ kết quả", tone: "warning" },
  SUCCEEDED: { text: "Thành công", tone: "positive" },
  FAILED: { text: "Không thành công", tone: "negative" },
  REVERSED: { text: "Đã hoàn tiền", tone: "neutral" },
};

export const isOpen = (transfer: Transfer) => ["CREATED", "PROCESSING", "PENDING", "UNKNOWN"].includes(transfer.status);

export const FAILURES: Record<string, string> = {
  insufficient_funds: "Số dư không đủ.",
  ACCOUNT_NOT_FOUND: "Ngân hàng nhận báo không có số tài khoản này.",
  ACCOUNT_CLOSED: "Ngân hàng nhận báo tài khoản đã đóng.",
  DECLINED: "Ngân hàng từ chối lệnh này.",
};

export const DISPUTE_REASONS: Record<Dispute["reason"], string> = {
  WRONG_RECEIVER: "Chuyển nhầm người",
  NOT_ME: "Không phải tôi chuyển",
  NOT_RECEIVED: "Người nhận chưa thấy tiền",
  OTHER: "Lý do khác",
};

export const DISPUTE_STATUS: Record<Dispute["status"], string> = {
  OPEN: "Đã tiếp nhận",
  UNDER_REVIEW: "Đang xem xét",
  EVIDENCE_REQUIRED: "Cần bạn bổ sung",
  WAITING_APPROVAL: "Chờ duyệt",
  RESOLVED: "Đã có kết quả",
  CLOSED: "Đã đóng",
};

/** The customer has not said yet whether this new device is theirs. */
export const isStrange = (signIn: SignIn) => signIn.outcome === "OK" && signIn.newDevice && !signIn.answer;

export const NEWS_SETTINGS: [NewsCategory, title: string, text: string][] = [
  ["MONEY", "Biến động số dư", "Báo ngay khi tiền vào hoặc ra"],
  ["BUDGET", "Sắp hết ngân sách", "Khi một danh mục dùng hết 80%"],
  ["CREDIT", "Trả sau đến hạn", "Trước 3 ngày và đúng ngày trả"],
  ["BILL", "Hoá đơn đến hạn", "Trước 3 ngày"],
  ["SAVINGS", "Sổ tiết kiệm đến hạn", "Trước 7 ngày"],
  ["OFFER", "Ưu đãi", "Mã giảm giá và hoàn tiền"],
];

export const CHECK_REASON: Record<IdentityReason, string> = {
  CARD_UNREADABLE: "Ảnh CCCD không đọc được",
  FACE_UNSURE: "Khuôn mặt chưa khớp rõ",
  WATCHLISTED: "Cần xác minh thêm thông tin",
  CARD_IN_USE: "CCCD này đã có tài khoản khác",
  CARD_EXPIRING: "CCCD sắp hết hạn",
  NAME_DIFFERS: "Tên trên CCCD khác tên tài khoản",
  ASKED_AGAIN: "Lộc cần ảnh CCCD mới",
};

export function identityStatus({ verified, check }: Profile): { text: string; tone: Tone } {
  if (verified) return { text: "Đã xong", tone: "positive" };
  if (check?.status === "IN_REVIEW") return { text: "Đang xem xét", tone: "warning" };
  if (check?.status === "RETAKE") return { text: "Cần chụp lại", tone: "warning" };
  if (check?.status === "REJECTED") return { text: "Chưa đạt", tone: "negative" };
  return { text: "Chưa làm", tone: "neutral" };
}

export const SOURCES: Record<PaySource, string> = { WALLET: "Ví Lộc", ACCOUNT: "Tài khoản Lộc" };

export const BILL_CATEGORIES: Record<BillCategory, string> = {
  ELECTRICITY: "Điện", WATER: "Nước", INTERNET: "Internet", MOBILE: "Di động", TUITION: "Học phí", APARTMENT: "Chung cư", TICKET: "Vé xe", OTHER: "Khác",
};

const BILL_TITLES: Partial<Record<BillCategory, string>> = { ELECTRICITY: "Tiền điện", WATER: "Tiền nước", TUITION: "Học phí", APARTMENT: "Phí chung cư" };

export const billTitle = (bill: { category: Bill["category"] | "PREPAID"; providerName: string }) =>
  BILL_TITLES[bill.category as BillCategory] ?? bill.providerName;
