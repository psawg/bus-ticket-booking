const ACCOUNT_NUMBER_REGEX = /^[A-Za-z0-9]{6,30}$/;

export function normalizeAccountNumber(raw) {
    return String(raw ?? '').trim().replace(/\s+/g, '');
}

/**
 * Kiểm tra hợp lệ dữ liệu hủy vé đã thanh toán (FR-005, data-model.md).
 * Trả về danh sách thông báo lỗi (mảng rỗng nếu hợp lệ).
 */
export function validateRefundBankInput({ refundBankName, refundAccountNumber, refundAccountHolder, reason } = {}) {
    const errors = [];
    const bank = String(refundBankName ?? '').trim();
    const account = normalizeAccountNumber(refundAccountNumber);
    const holder = String(refundAccountHolder ?? '').trim();
    const cleanReason = String(reason ?? '').trim();

    if (bank.length < 2 || bank.length > 100) {
        errors.push('Tên ngân hàng nhận hoàn tiền phải từ 2 đến 100 ký tự.');
    }
    if (!ACCOUNT_NUMBER_REGEX.test(account)) {
        errors.push('Số tài khoản nhận hoàn tiền phải gồm 6 đến 30 ký tự chữ hoặc số.');
    }
    if (holder.length < 2 || holder.length > 100) {
        errors.push('Tên chủ tài khoản nhận hoàn tiền phải từ 2 đến 100 ký tự.');
    }
    if (cleanReason.length > 255) {
        errors.push('Lý do hủy vé không được vượt quá 255 ký tự.');
    }
    return errors;
}

/**
 * Kiểm tra độ dài lý do hủy cho vé chưa thanh toán (không yêu cầu ngân hàng).
 */
export function validateCancelReason(reason) {
    const cleanReason = String(reason ?? '').trim();
    if (cleanReason.length > 255) {
        return 'Lý do hủy vé không được vượt quá 255 ký tự.';
    }
    return null;
}

/**
 * Kiểm tra độ dài ghi chú / mã giao dịch hoàn tiền tùy chọn (FR-012, data-model.md).
 */
export function validateRefundNote(note) {
    const clean = String(note ?? '').trim();
    if (clean.length > 255) {
        return 'Ghi chú / mã giao dịch hoàn tiền không được vượt quá 255 ký tự.';
    }
    return null;
}

/**
 * Định dạng chuỗi tóm tắt thông tin tài khoản nhận hoàn (trả về plain text, cần escapeHtml khi render).
 */
export function formatRefundBankSummary(ticket) {
    if (!ticket) return '';
    const parts = [ticket.refundBankName, ticket.refundAccountNumber, ticket.refundAccountHolder]
        .map((v) => String(v ?? '').trim())
        .filter(Boolean);
    return parts.join(' · ');
}

/**
 * Tính nhãn phần trăm hoàn tiền dựa trên refundAmount và totalPrice.
 */
export function calculateRefundPercentLabel(ticket) {
    const total = Number(ticket?.totalPrice ?? 0);
    const refund = Number(ticket?.refundAmount ?? 0);
    if (total <= 0 || refund <= 0) return '0%';
    const pct = Math.round((refund * 100) / total);
    return `${pct}%`;
}
