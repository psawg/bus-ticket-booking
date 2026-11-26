import { escapeHtml } from './format.js';

const FLASH_KEY = 'sgu_flash';

// Thông báo hiển thị ở trang kế tiếp sau khi chuyển hướng (thay cho flash attribute của Spring MVC)
export function setFlash(type, message) {
    sessionStorage.setItem(FLASH_KEY, JSON.stringify({ type, message }));
}

export function showAlert(container, type, message) {
    if (!container) return;
    container.innerHTML = `<div class="alert alert-${type} shadow-sm" role="alert">${escapeHtml(message)}</div>`;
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
