import { gql } from '../api.js';
import { requireRole } from '../auth.js';
import { renderNavbar, updateNotificationBadgeCount } from '../navbar.js';
import { renderFlash, showAlert } from '../flash.js';
import { escapeHtml, formatDateTime, safeInternalLink } from '../format.js';

const user = requireRole();
renderNavbar('notifications');
const $ = (id) => document.getElementById(id);
const flashBox = $('flash');
renderFlash(flashBox);

const ICONS = { BOOKING: 'ticket-perforated', CANCELLATION: 'x-circle', REFUND: 'cash-coin', TRIP_REMINDER: 'alarm' };

function render(items) {
    $('notificationList').innerHTML = items.length ? items.map((n) => {
        const href = safeInternalLink(n.link);
        const linkBtn = href
            ? `<a href="${escapeHtml(href)}" class="btn btn-sm btn-outline-secondary">Xem chi tiết</a>`
            : '';
        const readBtn = n.read
            ? ''
            : `<button type="button" class="btn btn-sm btn-outline-primary mark-read" data-id="${n.id}">Đánh dấu đã đọc</button>`;
        return `
        <article class="card border-0 shadow-sm rounded-4 ${n.read ? '' : 'border-start border-4 border-primary'}">
            <div class="card-body d-flex gap-3 align-items-start">
                <div class="rounded-circle bg-primary-subtle text-primary p-3"><i class="bi bi-${ICONS[n.type] || 'info-circle'} fs-5"></i></div>
                <div class="flex-grow-1">
                    <div class="d-flex justify-content-between gap-2"><h2 class="fs-6 fw-bold mb-1">${escapeHtml(n.title)}</h2><small class="text-muted">${formatDateTime(n.createdAt)}</small></div>
                    <p class="mb-2 text-secondary">${escapeHtml(n.message)}</p>
                    <div class="d-flex flex-wrap gap-2">${linkBtn}${readBtn}</div>
                </div>
            </div>
        </article>`;
    }).join('') : '<div class="card border-0 shadow-sm rounded-4"><div class="card-body text-center text-muted py-5"><i class="bi bi-bell-slash fs-1 d-block mb-2"></i>Chưa có thông báo.</div></div>';
}

async function load() {
    const { notifications } = await gql(`query { notifications { unreadCount items { id type title message link read createdAt } } }`);
    updateNotificationBadgeCount(notifications.unreadCount);
    render(notifications.items);
}

document.addEventListener('click', async (event) => {
    const button = event.target.closest('.mark-read');
    if (!button || button.disabled) return;
    button.disabled = true;
    try {
        await gql('mutation($id: ID!) { markNotificationRead(id: $id) { id read } }', { id: button.dataset.id });
        await load();
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
    } finally {
        button.disabled = false;
    }
});

$('btnReadAll').addEventListener('click', async () => {
    const btn = $('btnReadAll');
    if (btn.disabled) return;
    btn.disabled = true;
    try {
        await gql('mutation { markAllNotificationsRead }');
        await load();
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
    } finally {
        btn.disabled = false;
    }
});

if (user) load().catch((error) => showAlert(flashBox, 'danger', error.message));
