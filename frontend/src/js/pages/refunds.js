import { gql } from '../api.js';
import { requireRole } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, showAlert } from '../flash.js';
import { escapeHtml, formatDateTime, formatMoney, ticketStatusBadge } from '../format.js';
import { calculateRefundPercentLabel, validateRefundNote } from '../refund-policy.js';

const user = requireRole('EMPLOYEE', 'ADMIN');
renderNavbar('refunds');
const $ = (id) => document.getElementById(id);
const flashBox = $('flash');
renderFlash(flashBox);

const confirmModal = new bootstrap.Modal($('confirmRefundModal'));
let ticketsById = new Map();
let activeTicket = null;

const REFUND_FIELDS = `
    id ticketCode passengerName passengerPhone seatNumber totalPrice refundAmount
    status paymentStatus cancelReason cancelledAt gatewayTransactionNo gatewayBankCode
    refundBankName refundAccountNumber refundAccountHolder
    refundedAt refundedBy refundNote
    trip { departureTime route { departure destination } }
`;

function bankCell(tk) {
    if (!tk.refundBankName && !tk.refundAccountNumber && !tk.refundAccountHolder) {
        return '<span class="text-muted small fst-italic">Chưa cung cấp / Hoàn tại quầy</span>';
    }
    const accEsc = escapeHtml(tk.refundAccountNumber || '');
    return `
        <div class="small fw-semibold text-dark">${escapeHtml(tk.refundBankName || '—')}</div>
        <div class="small font-monospace d-flex align-items-center gap-1">
            <span>${accEsc || '—'}</span>
            ${tk.refundAccountNumber ? `<button type="button" class="btn btn-link btn-sm p-0 text-decoration-none" data-action="copy-acc" data-acc="${accEsc}" title="Sao chép số tài khoản"><i class="bi bi-clipboard"></i></button>` : ''}
        </div>
        <div class="small text-muted">${escapeHtml(tk.refundAccountHolder || '—')}</div>`;
}

function statusAndAuditCell(tk) {
    const parts = [ticketStatusBadge(tk)];
    if (tk.paymentStatus === 'REFUNDED') {
        if (tk.refundedBy) {
            parts.push(`<div class="small text-success mt-1"><i class="bi bi-person-check me-1"></i>${escapeHtml(tk.refundedBy)}</div>`);
        }
        if (tk.refundedAt) {
            parts.push(`<div class="small text-muted">${formatDateTime(tk.refundedAt)}</div>`);
        }
        if (tk.refundNote) {
            parts.push(`<div class="small text-info-emphasis"><i class="bi bi-receipt me-1"></i>${escapeHtml(tk.refundNote)}</div>`);
        }
    }
    return parts.join('');
}

function actionCell(tk) {
    if (tk.paymentStatus === 'REFUND_PENDING') {
        return `<button type="button" class="btn btn-sm btn-cta text-nowrap" data-action="open-confirm" data-id="${tk.id}">
            <i class="bi bi-check2-circle me-1"></i>Xác nhận
        </button>`;
    }
    return '<span class="text-muted small">Đã hoàn tất</span>';
}

function row(tk) {
    const route = tk.trip?.route
        ? `${escapeHtml(tk.trip.route.departure)} ➔ ${escapeHtml(tk.trip.route.destination)}`
        : '—';
    return `<tr>
        <td class="ps-4">
            <div class="font-monospace fw-bold text-primary">${escapeHtml(tk.ticketCode)}</div>
            <div class="small text-muted">${tk.cancelledAt ? `Hủy: ${formatDateTime(tk.cancelledAt)}` : ''}</div>
            ${tk.gatewayTransactionNo ? `<div class="small text-muted font-monospace">GD VNPay: ${escapeHtml(tk.gatewayTransactionNo)}</div>` : ''}
        </td>
        <td>
            <div class="fw-bold">${escapeHtml(tk.passengerName)}</div>
            <div class="small text-muted">${escapeHtml(tk.passengerPhone)}</div>
        </td>
        <td>
            <div class="fw-semibold text-dark">${route}</div>
            <div class="small text-muted tabular-nums">${formatDateTime(tk.trip?.departureTime)} · Ghế <span class="seat-pill ms-1">${escapeHtml(tk.seatNumber)}</span></div>
        </td>
        <td>
            <div class="fw-bold text-success tabular-nums">${formatMoney(tk.refundAmount ?? 0)}</div>
            <div class="small text-muted tabular-nums">Gốc: ${formatMoney(tk.totalPrice)} (${calculateRefundPercentLabel(tk)})</div>
        </td>
        <td class="small" style="max-width: 200px;">${escapeHtml(tk.cancelReason || '—')}</td>
        <td>${bankCell(tk)}</td>
        <td>${statusAndAuditCell(tk)}</td>
        <td class="text-end pe-4">${actionCell(tk)}</td>
    </tr>`;
}

async function refreshSummary() {
    try {
        const data = await gql(`query { refundTickets(paymentStatus: "ALL") { paymentStatus refundAmount } }`);
        const all = data.refundTickets ?? [];
        const pending = all.filter((t) => t.paymentStatus === 'REFUND_PENDING');
        const completed = all.filter((t) => t.paymentStatus === 'REFUNDED');
        const sum = (list) => list.reduce((acc, t) => acc + Number(t.refundAmount ?? 0), 0);

        $('kpiPendingCount').textContent = pending.length;
        $('kpiPendingAmount').textContent = formatMoney(sum(pending));
        $('kpiCompletedCount').textContent = completed.length;
        $('kpiCompletedAmount').textContent = formatMoney(sum(completed));
    } catch {
        // KPI lỗi sẽ hiển thị cảnh báo ở loadList
    }
}

async function loadList() {
    const keyword = $('keywordInput').value.trim() || null;
    const paymentStatus = $('paymentStatusSelect').value;
    try {
        const data = await gql(`query($kw: String, $ps: String) {
            refundTickets(keyword: $kw, paymentStatus: $ps) { ${REFUND_FIELDS} }
        }`, { kw: keyword, ps: paymentStatus });
        const list = data.refundTickets ?? [];
        ticketsById = new Map(list.map((t) => [String(t.id), t]));
        $('refundCountBadge').textContent = `Tổng: ${list.length} vé`;
        $('refundsTableBody').innerHTML = list.length
            ? list.map(row).join('')
            : '<tr><td colspan="8" class="text-center py-5 text-muted">Không có yêu cầu hoàn tiền nào phù hợp bộ lọc.</td></tr>';
    } catch (error) {
        $('refundsTableBody').innerHTML = '';
        showAlert(flashBox, 'danger', error.message);
    }
}

async function loadAll() {
    await Promise.all([refreshSummary(), loadList()]);
}

function showModalError(msg) {
    const box = $('confirmModalError');
    if (!msg) {
        box.classList.add('d-none');
        box.textContent = '';
        return;
    }
    box.textContent = msg;
    box.classList.remove('d-none');
}

$('refundsTableBody').addEventListener('click', async (event) => {
    const btn = event.target.closest('button[data-action]');
    if (!btn) return;
    const action = btn.dataset.action;

    if (action === 'copy-acc') {
        const acc = btn.dataset.acc;
        try {
            await navigator.clipboard.writeText(acc);
            showAlert(flashBox, 'info', `Đã sao chép số tài khoản ${acc}.`);
        } catch {
            showAlert(flashBox, 'warning', `Số tài khoản: ${acc}`);
        }
        return;
    }

    if (action === 'open-confirm') {
        activeTicket = ticketsById.get(String(btn.dataset.id));
        if (!activeTicket) return;
        showModalError('');
        $('mTicketCode').textContent = activeTicket.ticketCode;
        $('mPassenger').textContent = `${activeTicket.passengerName} (${activeTicket.passengerPhone})`;
        $('mRefundAmount').textContent = formatMoney(activeTicket.refundAmount ?? activeTicket.totalPrice);
        $('mBankInfo').innerHTML = (activeTicket.refundBankName || activeTicket.refundAccountNumber || activeTicket.refundAccountHolder)
            ? `<div><strong>Ngân hàng:</strong> ${escapeHtml(activeTicket.refundBankName || '—')}</div>
               <div><strong>Số tài khoản:</strong> <span class="font-monospace">${escapeHtml(activeTicket.refundAccountNumber || '—')}</span></div>
               <div><strong>Chủ tài khoản:</strong> ${escapeHtml(activeTicket.refundAccountHolder || '—')}</div>`
            : '<div class="text-muted fst-italic">Chưa có thông tin ngân hàng (hoàn tiền trực tiếp tại quầy).</div>';
        $('refundNoteInput').value = '';
        $('btnConfirmRefundSubmit').disabled = false;
        confirmModal.show();
    }
});

$('btnConfirmRefundSubmit').addEventListener('click', async () => {
    if (!activeTicket) return;
    showModalError('');
    const note = $('refundNoteInput').value.trim();
    const noteErr = validateRefundNote(note);
    if (noteErr) {
        showModalError(noteErr);
        return;
    }

    const submitBtn = $('btnConfirmRefundSubmit');
    submitBtn.disabled = true;
    try {
        const data = await gql(`mutation($id: ID!, $note: String) {
            confirmRefund(ticketId: $id, refundNote: $note) { ticketCode paymentStatus refundedBy }
        }`, { id: activeTicket.id, note: note || null });
        confirmModal.hide();
        showAlert(flashBox, 'success', `Đã xác nhận hoàn tiền thành công cho vé ${data.confirmRefund.ticketCode} (Người duyệt: ${data.confirmRefund.refundedBy}).`);
        await loadAll();
    } catch (error) {
        showModalError(error.message);
        submitBtn.disabled = false;
    }
});

$('refundFilterForm').addEventListener('submit', (event) => {
    event.preventDefault();
    loadList();
});
$('paymentStatusSelect').addEventListener('change', loadList);
$('btnResetRefunds').addEventListener('click', () => {
    $('keywordInput').value = '';
    $('paymentStatusSelect').value = 'REFUND_PENDING';
    loadAll();
});

if (user) loadAll();
