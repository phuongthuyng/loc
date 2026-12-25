import type { Tone } from "./labels";
import type { Order, PaymentAttempt, Settlement, ShopRole, WebhookMessage } from "./types";

export const METHODS: Record<PaymentAttempt["method"], string> = { VIETQR: "VietQR", LOC: "Tài khoản Lộc" };

type Label = { text: string; tone: Tone };

export type OrderState = "OPEN" | "WAITING" | "PAID" | "REFUNDING" | "PARTLY_REFUNDED" | "REFUNDED" | "EXPIRED";

export const ORDER_STATES: Record<OrderState, Label> = {
  OPEN: { text: "Chờ khách trả", tone: "warning" },
  WAITING: { text: "Chờ ngân hàng", tone: "warning" },
  PAID: { text: "Thành công", tone: "positive" },
  REFUNDING: { text: "Đang hoàn tiền", tone: "warning" },
  PARTLY_REFUNDED: { text: "Hoàn một phần", tone: "neutral" },
  REFUNDED: { text: "Đã hoàn tiền", tone: "neutral" },
  EXPIRED: { text: "Hết hạn", tone: "neutral" },
};

export const isRunning = (status?: PaymentAttempt["status"]) => status === "PROCESSING" || status === "UNKNOWN";

/** One word for an order, its last try and its refunds, which the backend keeps apart. */
export function orderState(order: Order, now = Date.now()): OrderState {
  if (order.status === "SUCCEEDED") {
    if (order.refunds.some((refund) => isRunning(refund.status))) return "REFUNDING";
    if (!order.refunds.some((refund) => refund.status === "SUCCEEDED")) return "PAID";
    return order.refundableAmount > 0 ? "PARTLY_REFUNDED" : "REFUNDED";
  }
  if (order.status === "PENDING" && isRunning(order.lastAttempt?.status)) return "WAITING";
  // The backend marks an order as expired a few seconds after its time ran out.
  return order.status === "EXPIRED" || new Date(order.expiresAt).getTime() <= now ? "EXPIRED" : "OPEN";
}

export const REFUND_STATUS: Record<PaymentAttempt["status"], Label> = {
  PROCESSING: { text: "Đang hoàn", tone: "warning" },
  UNKNOWN: { text: "Chờ ngân hàng", tone: "warning" },
  SUCCEEDED: { text: "Đã hoàn", tone: "positive" },
  FAILED: { text: "Không hoàn được", tone: "negative" },
};

export const SETTLEMENT_STATUS: Record<Settlement["status"], Label> = {
  CALCULATED: { text: "Chờ duyệt", tone: "warning" },
  HELD: { text: "Đang tạm giữ", tone: "warning" },
  APPROVED: { text: "Đang chuyển", tone: "warning" },
  PROCESSING: { text: "Đang chuyển", tone: "warning" },
  UNKNOWN: { text: "Chờ ngân hàng", tone: "warning" },
  RETRYING: { text: "Đang chuyển lại", tone: "warning" },
  PAID: { text: "Đã về", tone: "positive" },
  FAILED: { text: "Chưa chuyển được", tone: "negative" },
  CANCELLED: { text: "Đã huỷ", tone: "neutral" },
};

export const WEBHOOK_STATUS: Record<WebhookMessage["status"], Label> = {
  PENDING: { text: "Chờ gửi", tone: "neutral" },
  RETRYING: { text: "Đang gửi lại", tone: "warning" },
  DELIVERED: { text: "Đã nhận", tone: "positive" },
  EXHAUSTED: { text: "Hết lượt gửi", tone: "negative" },
};

export const ROLES: Record<ShopRole, string> = { OWNER: "Chủ shop", MANAGER: "Quản lý", ACCOUNTANT: "Kế toán", STAFF: "Nhân viên" };

export type Permission = "CREATE_PAYMENT" | "REFUND" | "VIEW_SETTLEMENTS" | "MANAGE";

const ALLOWED: Record<ShopRole, Permission[]> = {
  OWNER: ["CREATE_PAYMENT", "REFUND", "VIEW_SETTLEMENTS", "MANAGE"],
  MANAGER: ["CREATE_PAYMENT", "REFUND", "VIEW_SETTLEMENTS"],
  ACCOUNTANT: ["VIEW_SETTLEMENTS"],
  STAFF: ["CREATE_PAYMENT"],
};

/** Only decides what to show. The backend checks the role of every request. */
export const may = (role: ShopRole, permission: Permission) => ALLOWED[role].includes(permission);
