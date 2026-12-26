import { ApiError } from "./client";

const MESSAGES: Record<string, string> = {
  wrong_pin: "Mã PIN chưa đúng. Nhập sai nhiều lần thì tài khoản bị khoá 15 phút.",
  pin_locked: "Nhập sai PIN quá nhiều lần. Thử lại sau 15 phút.",
  pin_exposed: "Mã PIN này đã bị lộ. Đổi mã PIN mới rồi thử lại.",
  bank_unavailable: "Ngân hàng nhận chưa trả lời. Thử lại sau ít phút.",
  recipient_exists: "Người này đã có trong danh sách.",
  recipient_not_saved: "Người nhận này đã được xoá.",
  transfer_in_progress: "Lệnh trước tới người này chưa có kết quả.",
  order_not_waiting: "Lệnh này đã hết hạn hoặc đã được xử lý.",
  order_not_found: "Không tìm thấy lệnh này.",
  sign_in_expired: "Yêu cầu đăng nhập đã hết hạn.",
  sign_in_not_found: "Yêu cầu đăng nhập đã hết hạn.",
  sign_in_is_current: "Đây là máy bạn đang dùng.",
  pin_required: "Nới hạn mức cần mã PIN.",
  phone_taken: "Số điện thoại này đã có tài khoản. Đăng nhập nhé.",
  insufficient_funds: "Số dư không đủ. Tiền chưa bị trừ.",
  amount_invalid: "Số tiền chưa hợp lệ.",
  invalid_request: "Thông tin chưa hợp lệ. Kiểm tra lại các ô đã nhập.",
  same_account: "Đây là tài khoản của chính bạn.",
  recipient_not_found: "Không có tài khoản Lộc nào mang số này.",
  account_not_found: "Ngân hàng không có số tài khoản này.",
  transfer_not_found: "Không tìm thấy lệnh chuyển tiền này.",
  dispute_open: "Giao dịch này đang được tra soát.",
  transfer_not_disputable: "Tiền của lệnh này đã về lại tài khoản.",
  too_many_cards: "Mỗi người có tối đa 5 thẻ. Huỷ bớt một thẻ để mở thẻ mới.",
  too_many_jars: "Bạn đã có đủ số hũ tối đa.",
  jar_closed: "Hũ này đã đóng.",
  deposit_closed: "Sổ này đã tất toán.",
  monthly_payment_incomplete: "Bỏ vào mỗi tháng cần cả số tiền và ngày.",
  payment_expired: "Yêu cầu thanh toán đã hết hạn.",
  payment_paid: "Đơn này đã được thanh toán.",
  attempt_in_progress: "Lần trả trước chưa có kết quả. Đừng trả lại lần nữa.",
  merchant_not_payable: "Cửa hàng đang tạm ngưng nhận tiền.",
  idempotency_conflict: "Yêu cầu bị trùng. Quay lại rồi thử lại.",
  pin_unchanged: "Mã PIN mới phải khác mã cũ.",
  session_not_found: "Thiết bị này đã đăng xuất rồi.",
  payment_not_found: "Không có yêu cầu thanh toán này.",
  session_ended: "Phiên đăng nhập đã hết. Đăng nhập lại nhé.",
  unauthenticated: "Phiên đăng nhập đã hết. Đăng nhập lại nhé.",
  unreachable: "Chưa kết nối được. Kiểm tra mạng rồi thử lại, Lộc không trừ tiền hai lần.",
};

export function errorText(error: unknown): string {
  const code = error instanceof ApiError ? error.code : "";
  return MESSAGES[code] ?? "Có lỗi xảy ra. Thử lại sau ít phút.";
}
