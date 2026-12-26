import { ApiError } from "./api";

const MESSAGES: Record<string, string> = {
  wrong_credentials: "Email, mật khẩu hoặc mã xác thực chưa đúng.",
  sign_in_locked: "Sai quá 5 lần. Thử lại sau 15 phút.",
  setup_code_invalid: "Mã mời sai, đã dùng hoặc quá 24 giờ. Nhờ Quản trị mời lại.",
  session_ended: "Phiên làm việc đã hết. Đăng nhập lại để làm tiếp.",
  unauthenticated: "Phiên làm việc đã hết. Đăng nhập lại để làm tiếp.",
  not_allowed: "Vai trò của bạn không được làm việc này.",
  invalid_request: "Thông tin chưa hợp lệ. Kiểm tra lại các ô đã nhập.",
  identity_check_decided: "Hồ sơ này đã có người xử lý. Tải lại trang nhé.",
  identity_missing: "Khách chưa định danh lần nào nên chưa có gì để yêu cầu lại.",
  self_approval: "Bạn tạo yêu cầu này nên người khác phải duyệt.",
  already_decided: "Yêu cầu này đã được người khác xử lý. Tải lại trang nhé.",
  approval_pending: "Việc này đã có một yêu cầu đang chờ duyệt.",
  application_incomplete: "Hồ sơ còn thiếu, hoặc tên tài khoản nhận tiền chưa trùng tên người đại diện.",
  merchant_status_invalid: "Trạng thái cửa hàng đã đổi. Tải lại trang nhé.",
  merchant_not_payable: "Cửa hàng đang bị khoá hoặc chưa có tài khoản nhận tiền.",
  payout_account_changed: "Cửa hàng đã đổi tài khoản nhận tiền sau khi có yêu cầu. Từ chối rồi tạo yêu cầu mới.",
  settlement_status_invalid: "Trạng thái kỳ tiền về đã đổi. Tải lại trang nhé.",
  wallet_insufficient: "Ví cửa hàng không đủ tiền.",
  dispute_status_invalid: "Yêu cầu tra soát này đã chuyển bước. Tải lại trang nhé.",
  transfer_not_found: "Không có giao dịch nào mang mã này.",
  transfer_not_waiting: "Giao dịch này đã có kết quả, không cần hỏi lại.",
  transfer_not_reversible: "Chỉ hoàn tác được giao dịch đã xong giữa hai tài khoản Lộc.",
  receiver_insufficient: "Người nhận không còn đủ tiền nên chưa hoàn tác được. Chưa có khoản nào thay đổi.",
  run_in_progress: "Ngày này đang được đối soát.",
  day_not_over: "Ngày này chưa có sao kê đầy đủ.",
  statement_unavailable: "Ngân hàng chưa gửi sao kê. Thử lại sau ít phút.",
  item_closed: "Dòng lệch này đã được xử lý.",
  item_not_waiting: "Dòng này không chờ ngân hàng trả lời.",
  order_already_final: "Lệnh này đã có kết quả khác, không ghi đè được.",
  email_taken: "Email này đã là của một nhân viên.",
  role_unchanged: "Người này đang giữ đúng vai trò đó.",
  too_few_admins: "Phải còn ít nhất hai Quản trị.",
  own_account: "Bạn không tự khoá mình được.",
  unreachable: "Chưa kết nối được máy chủ. Đừng duyệt hay hoàn tiền lúc này.",
};

export function errorText(error: unknown): string {
  const code = error instanceof ApiError ? error.code : "";
  return MESSAGES[code] ?? "Có lỗi xảy ra. Thử lại sau ít phút.";
}
