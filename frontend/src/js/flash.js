import { escapeHtml } from './format.js';

const FLASH_KEY = 'sgu_flash';

const ALERT_ICONS = {
    success: 'bi-check-circle-fill',
    warning: 'bi-exclamation-triangle-fill',
    danger: 'bi-x-octagon-fill',
    info: 'bi-info-circle-fill',
};

// Thông báo hiển thị ở trang kế tiếp sau khi chuyển hướng (thay cho flash attribute của Spring MVC)
export function setFlash(type, message) {
    sessionStorage.setItem(FLASH_KEY, JSON.stringify({ type, message }));
}

export function showAlert(container, type, message) {
    if (!container) return;
    const icon = ALERT_ICONS[type] || 'bi-info-circle-fill';
    container.innerHTML = `
        <div class="alert alert-${type} alert-dismissible fade show d-flex align-items-center gap-2 mb-3" role="alert">
            <i class="bi ${icon} flex-shrink-0"></i>
            <div class="flex-grow-1 fw-medium">${escapeHtml(message)}</div>
            <button type="button" class="btn-close" data-bs-dismiss="alert" aria-label="Đóng thông báo"></button>
        </div>`;
}

export function renderFlash(container) {
    const raw = sessionStorage.getItem(FLASH_KEY);
    if (!raw) return;
    sessionStorage.removeItem(FLASH_KEY);
    try {
        const { type, message } = JSON.parse(raw);
        showAlert(container, type, message);
    } catch {
        // dữ liệu hỏng thì bỏ qua
    }
}
