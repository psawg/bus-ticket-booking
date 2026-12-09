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

const ICONS = {
    BOOKING: { icon: 'ticket-perforated-fill', chip: 'bg-primary-subtle text-primary' },
    CANCELLATION: { icon: 'x-circle-fill', chip: 'bg-danger-subtle text-danger' },
    REFUND: { icon: 'cash-coin', chip: 'bg-success-subtle text-success' },
    TRIP_REMINDER: { icon: 'alarm-fill', chip: 'bg-warning-subtle text-warning-emphasis' },
};

function render(items) {
    $('notificationList').innerHTML = items.length ? items.map((n) => {
        const href = safeInternalLink(n.link);
        const linkBtn = href
            ? `<a href="${escapeHtml(href)}" class="btn btn-sm btn-outline-secondary">Xem chi tiết <i class="bi bi-arrow-right ms-1"></i></a>`
            : '';
        const readBtn = n.read
            ? ''
            : `<button type="button" class="btn btn-sm btn-outline-primary mark-read" data-id="${n.id}"><i class="bi bi-check2 me-1"></i>Đánh dấu đã đọc</button>`;
        const meta = ICONS[n.type] || { icon: 'info-circle-fill', chip: 'bg-primary-subtle text-primary' };
        const unreadDot = n.read ? '' : '<span class="unread-dot" title="Thông báo chưa đọc"></span>';
        const actionsWrap = (linkBtn || readBtn) ? `<div class="d-flex flex-wrap gap-2 mt-2">${linkBtn}${readBtn}</div>` : '';

        return `
        <article class="card notification-card ${n.read ? '' : 'is-unread'}">
            <div class="card-body p-3 p-md-4 d-flex gap-3 align-items-start">
                <div class="stat-chip ${meta.chip}" style="width:44px;height:44px;border-radius:12px;font-size:1.15rem;">
                    <i class="bi bi-${meta.icon}"></i>
                </div>
                <div class="flex-grow-1 min-w-0">
                    <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-1">
                        <div class="d-flex align-items-center gap-2">
                            ${unreadDot}
                            <h2 class="fs-6 ${n.read ? 'fw-semibold text-dark' : 'fw-bold text-primary'} mb-0">${escapeHtml(n.title)}</h2>
                        </div>
                        <small class="text-muted tabular-nums">${formatDateTime(n.createdAt)}</small>
                    </div>
                    <p class="mb-0 text-dark small">${escapeHtml(n.message)}</p>
                    ${actionsWrap}
                </div>
            </div>
        </article>`;
    }).join('') : '<div class="card"><div class="card-body text-center text-muted py-5"><i class="bi bi-bell-slash fs-1 d-block mb-2 opacity-50"></i>Chưa có thông báo nào.</div></div>';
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
