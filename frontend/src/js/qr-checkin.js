const QR_PREFIX = 'SGU-TICKET|';

/**
 * Trích xuất mã vé chuẩn hóa (chữ hoa, cắt khoảng trắng) từ chuỗi QR:
 * - Hỗ trợ "SGU-TICKET|<ticketCode>" (không phân biệt chữ hoa/thường ở tiền tố)
 * - Hỗ trợ mã vé thuần "<ticketCode>"
 * - Trả về null nếu chuỗi rỗng hoặc không có mã vé sau dấu "|"
 */
export function parseQrTicketCode(rawText) {
    if (typeof rawText !== 'string') return null;
    const trimmed = rawText.trim();
    if (!trimmed) return null;

    if (trimmed.toUpperCase().startsWith(QR_PREFIX)) {
        const extracted = trimmed.slice(QR_PREFIX.length).trim();
        return extracted ? extracted.toUpperCase() : null;
    }

    return trimmed.toUpperCase();
}

/**
 * Chống gửi request trùng khi camera đọc liên tiếp cùng 1 mã QR trong khoảng cooldownMs (mặc định 2500ms).
 */
export function shouldSkipDuplicateScan(code, lastScan, nowMs, cooldownMs = 2500) {
    if (!code || !lastScan || !lastScan.code) return false;
    const normalizedCode = String(code).trim().toUpperCase();
    const lastCode = String(lastScan.code).trim().toUpperCase();
    if (normalizedCode !== lastCode) return false;
    const elapsed = Number(nowMs) - Number(lastScan.at ?? 0);
    return elapsed >= 0 && elapsed < cooldownMs;
}

/**
 * Ánh xạ 7 mã QrScanResult.code từ backend sang thông tin hiển thị tiếng Việt thân thiện
 * (không hiển thị mã enum kỹ thuật thô cho người dùng cuối).
 */
export function classifyScanFeedback(scanResult) {
    const code = scanResult?.code || 'NOT_FOUND';
    const message = scanResult?.message || '';

    switch (code) {
        case 'CHECKED_IN_OK':
            return {
                tone: 'success',
                cardClass: 'border-success bg-success-subtle',
                badgeClass: 'bg-success text-white',
                badgeText: 'Đã lên xe',
                icon: 'bi-check-circle-fill text-success',
                title: 'Đã xác nhận lên xe thành công!',
                description: message || 'Hành khách đã được ghi nhận lên xe.',
                canManualCheckIn: false,
                sound: 'success',
            };
        case 'VALID':
            return {
                tone: 'valid',
                cardClass: 'border-primary bg-white',
                badgeClass: 'bg-primary text-white',
                badgeText: 'Vé hợp lệ',
                icon: 'bi-patch-check-fill text-primary',
                title: 'Vé hợp lệ — Sẵn sàng lên xe',
                description: message || 'Bấm "Xác nhận lên xe" để hoàn tất soát vé.',
                canManualCheckIn: true,
                sound: 'success',
            };
        case 'ALREADY_CHECKED_IN':
            return {
                tone: 'danger',
                cardClass: 'border-danger bg-danger-subtle',
                badgeClass: 'bg-danger text-white',
                badgeText: 'Đã sử dụng',
                icon: 'bi-exclamation-octagon-fill text-danger',
                title: 'Cảnh báo: Vé đã được check-in trước đó',
                description: message || 'Vé này đã được soát lên xe trước đó, vui lòng kiểm tra lại.',
                canManualCheckIn: false,
                sound: 'error',
            };
        case 'CANCELLED':
            return {
                tone: 'danger',
                cardClass: 'border-danger bg-danger-subtle',
                badgeClass: 'bg-danger text-white',
                badgeText: 'Vé đã hủy',
                icon: 'bi-x-octagon-fill text-danger',
                title: 'Cảnh báo: Vé đã bị hủy',
                description: message || 'Vé không còn hiệu lực sử dụng.',
                canManualCheckIn: false,
                sound: 'error',
            };
        case 'UNPAID':
            return {
                tone: 'danger',
                cardClass: 'border-danger bg-danger-subtle',
                badgeClass: 'bg-danger text-white',
                badgeText: 'Chưa thanh toán',
                icon: 'bi-exclamation-triangle-fill text-danger',
                title: 'Cảnh báo: Vé chưa thanh toán',
                description: message || 'Không thể xác nhận lên xe cho vé chưa hoàn tất thanh toán.',
                canManualCheckIn: false,
                sound: 'error',
            };
        case 'WRONG_TRIP':
            return {
                tone: 'danger',
                cardClass: 'border-danger bg-danger-subtle',
                badgeClass: 'bg-danger text-white',
                badgeText: 'Sai chuyến xe',
                icon: 'bi-sign-stop-fill text-danger',
                title: 'Cảnh báo: Vé không thuộc chuyến đang soát',
                description: message || 'Vé thuộc một chuyến xe khác với chuyến đang chọn.',
                canManualCheckIn: false,
                sound: 'error',
            };
        case 'NOT_FOUND':
        default:
            return {
                tone: 'danger',
                cardClass: 'border-danger bg-danger-subtle',
                badgeClass: 'bg-danger text-white',
                badgeText: 'Không hợp lệ',
                icon: 'bi-question-octagon-fill text-danger',
                title: 'Cảnh báo: Không tìm thấy vé',
                description: message || 'Mã QR không khớp với bất kỳ vé nào trong hệ thống.',
                canManualCheckIn: false,
                sound: 'error',
            };
    }
}
