import { gql } from '../api.js';
import { requireRole } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, showAlert } from '../flash.js';
import { escapeHtml, formatDateTime, formatMoney, ticketStatusBadge } from '../format.js';
import { printETickets, renderETicketCardsHtml } from '../eticket-view.js';
import {
    calculateRefundPercentLabel,
    formatRefundBankSummary,
    normalizeAccountNumber,
    validateCancelReason,
    validateRefundBankInput,
} from '../refund-policy.js';

const RETURN_PROMPT_KEY = 'sgu_return_prompt';
const STAR_LABELS = { 1: 'Rất tệ', 2: 'Không hài lòng', 3: 'Bình thường', 4: 'Tốt', 5: 'Tuyệt vời' };

const user = requireRole();
renderNavbar('my-tickets');
const $ = (id) => document.getElementById(id);
const flashBox = $('flash');
renderFlash(flashBox);

const cancelModal = new bootstrap.Modal($('cancelModal'));
const reviewModal = new bootstrap.Modal($('reviewModal'));
const eTicketModal = new bootstrap.Modal($('eTicketModal'));
let ticketsById = {};
let activeTicketId = null;
let activeETicket = null;
let activePreview = null;
let rating = 5;
const resendCooldownUntil = new Map();
let resendCountdownTimer = null;

function showReturnPrompt() {
    const raw = sessionStorage.getItem(RETURN_PROMPT_KEY);
    if (!raw) return;
    sessionStorage.removeItem(RETURN_PROMPT_KEY);
    try {
        const { id, label } = JSON.parse(raw);
        const box = $('returnPrompt');
        box.innerHTML = `<div class="fw-semibold"><i class="bi bi-arrow-repeat me-2"></i>Vé khứ hồi: Đặt tiếp chuyến về <strong>${escapeHtml(label)}</strong></div>
            <a href="seat-selection.html?tripId=${encodeURIComponent(id)}" class="btn btn-success fw-bold">Đặt chuyến về ngay ➔</a>`;
        box.classList.remove('d-none');
        box.classList.add('d-flex');
    } catch {
        // bỏ qua dữ liệu hỏng
    }
}

function statusDetailsCell(tk) {
    const parts = [ticketStatusBadge(tk)];
    if (tk.status === 'CANCELLED') {
        if (tk.paymentStatus === 'REFUND_PENDING' || tk.paymentStatus === 'REFUNDED') {
            parts.push(`<div class="small fw-semibold text-success mt-1">Hoàn: ${formatMoney(tk.refundAmount)} (${calculateRefundPercentLabel(tk)})</div>`);
        } else {
            parts.push(`<div class="small text-muted mt-1">Số tiền hoàn: ${formatMoney(tk.refundAmount ?? 0)}</div>`);
        }
        const bankSummary = formatRefundBankSummary(tk);
        if (bankSummary) {
            parts.push(`<div class="small text-muted"><i class="bi bi-bank me-1"></i>${escapeHtml(bankSummary)}</div>`);
        }
        if (tk.cancelReason) {
            parts.push(`<div class="small text-muted"><i class="bi bi-chat-left-text me-1"></i>${escapeHtml(tk.cancelReason)}</div>`);
        }
        if (tk.refundedAt) {
            parts.push(`<div class="small text-info-emphasis"><i class="bi bi-check2-all me-1"></i>Đã hoàn lúc ${formatDateTime(tk.refundedAt)}</div>`);
        }
        if (tk.refundNote) {
            parts.push(`<div class="small text-muted"><i class="bi bi-receipt me-1"></i>Ghi chú hoàn: ${escapeHtml(tk.refundNote)}</div>`);
        }
    }
    return parts.join('');
}

function isQrEligible(tk) {
    return tk
        && tk.paymentStatus === 'PAID'
        && (tk.status === 'BOOKED' || tk.status === 'CHECKED_IN')
        && Boolean(tk.qrCodeDataUrl);
}

function actionCell(tk) {
    if (tk.status === 'PENDING_PAYMENT') {
        return `<div class="d-inline-flex gap-1">
            <a href="payment.html?ref=${encodeURIComponent(tk.paymentRef)}" class="btn btn-sm btn-primary fw-bold"><i class="bi bi-credit-card me-1"></i>Thanh toán tiếp</a>
            <button type="button" class="btn btn-sm btn-outline-danger" data-action="cancel" data-id="${tk.id}">Hủy vé</button>
        </div>`;
    }
    if (tk.status === 'BOOKED') {
        const qrBtn = isQrEligible(tk)
            ? `<button type="button" class="btn btn-sm btn-primary fw-semibold" data-action="qr" data-id="${tk.id}"><i class="bi bi-qr-code me-1"></i>Xem vé QR</button>`
            : '';
        return `<div class="d-inline-flex flex-wrap justify-content-end gap-1">
            ${qrBtn}
            <button type="button" class="btn btn-sm btn-outline-danger fw-semibold" data-action="cancel" data-id="${tk.id}"><i class="bi bi-x-circle me-1"></i>Hủy vé</button>
        </div>`;
    }
    if (tk.status === 'CHECKED_IN') {
        const qrBtn = isQrEligible(tk)
            ? `<button type="button" class="btn btn-sm btn-outline-primary fw-semibold" data-action="qr" data-id="${tk.id}"><i class="bi bi-qr-code me-1"></i>Xem vé QR</button>`
            : '';
        const reviewPart = tk.review
            ? `<span class="small text-accent fw-bold align-self-center">${'<i class="bi bi-star-fill"></i>'.repeat(tk.review.rating)} <span class="text-muted">Đã đánh giá</span></span>`
            : `<button type="button" class="btn btn-sm btn-outline-warning fw-semibold" data-action="review" data-id="${tk.id}"><i class="bi bi-star me-1"></i>Đánh giá chuyến đi</button>`;
        return `<div class="d-inline-flex flex-wrap justify-content-end gap-1">${qrBtn}${reviewPart}</div>`;
    }
    return '<span class="text-muted small">—</span>';
}

function row(tk) {
    const trip = tk.trip;
    const txLine = tk.gatewayTransactionNo
        ? `<div class="small text-muted fw-normal">Mã GD: ${escapeHtml(tk.gatewayTransactionNo)}</div>`
        : '';
    return `<tr>
        <td class="ps-4 font-monospace fw-bold text-primary">${escapeHtml(tk.ticketCode)}${txLine}</td>
        <td>
            <div class="fw-bold text-dark">${trip?.route ? `${escapeHtml(trip.route.departure)} ➔ ${escapeHtml(trip.route.destination)}` : ''}</div>
            <div class="small text-muted">${formatDateTime(trip?.departureTime)}</div>
        </td>
        <td>${trip?.bus ? `<span class="small fw-semibold">${escapeHtml(trip.bus.busName)}</span><br>
            <span class="badge bg-light text-dark border font-monospace">${escapeHtml(trip.bus.licensePlate)}</span>` : ''}</td>
        <td><span class="badge bg-dark fs-6">${escapeHtml(tk.seatNumber)}</span></td>
        <td><div class="fw-semibold">${escapeHtml(tk.passengerName)}</div><div class="small text-muted">${escapeHtml(tk.passengerPhone)}</div></td>
        <td class="fw-bold text-success">${formatMoney(tk.totalPrice)}</td>
        <td>${statusDetailsCell(tk)}</td>
        <td class="text-end pe-4">${actionCell(tk)}</td>
    </tr>`;
}

async function load() {
    try {
        const data = await gql(`query { myTickets {
            id ticketCode seatNumber passengerName passengerPhone passengerEmail totalPrice status paymentStatus paymentRef
            qrPayload qrCodeDataUrl
            gatewayTransactionNo gatewayBankCode
            refundAmount cancelReason cancelledAt refundBankName refundAccountNumber refundAccountHolder
            refundedAt refundedBy refundNote
            review { rating }
            trip { departureTime route { departure destination } bus { busName licensePlate } }
        } }`);
        const tickets = data.myTickets ?? [];
        ticketsById = Object.fromEntries(tickets.map((t) => [String(t.id), t]));
        $('ticketsBody').innerHTML = tickets.length
            ? tickets.map(row).join('')
            : `<tr><td colspan="8" class="text-center py-5 text-muted">Bạn chưa đặt vé xe nào. <a href="index.html#danh-sach-chuyen" class="fw-bold text-decoration-none">Chọn chuyến xe ngay</a></td></tr>`;
    } catch (error) {
        $('ticketsBody').innerHTML = '';
        showAlert(flashBox, 'danger', error.message);
    }
}

function showCancelModalError(message) {
    const box = $('cancelModalError');
    if (!message) {
        box.classList.add('d-none');
        box.textContent = '';
        return;
    }
    box.textContent = message;
    box.classList.remove('d-none');
}

function renderCancelPreview(tk, preview) {
    activePreview = preview;
    $('cancelModalLoading').classList.add('d-none');

    if (!preview.canCancel) {
        $('cancelAllowedBox').classList.add('d-none');
        $('cancelBlockedBox').classList.remove('d-none');
        $('cancelBlockedReason').textContent = preview.blockReason || 'Vé này không đủ điều kiện tự hủy.';
        $('btnConfirmCancel').disabled = true;
        $('btnConfirmCancel').classList.add('d-none');
        return;
    }

    $('cancelBlockedBox').classList.add('d-none');
    $('cancelAllowedBox').classList.remove('d-none');
    $('btnConfirmCancel').classList.remove('d-none');
    $('btnConfirmCancel').disabled = false;

    const routeText = tk.trip?.route
        ? `${escapeHtml(tk.trip.route.departure)} ➔ ${escapeHtml(tk.trip.route.destination)}`
        : '';

    const feeRow = preview.requiresRefundAccount
        ? `<div class="d-flex justify-content-between small text-muted">
               <span>Phí hủy (${preview.feePercentage}%)</span>
               <span class="fw-semibold text-danger">− ${formatMoney(preview.feeAmount)}</span>
           </div>`
        : '';

    $('cancelSummary').innerHTML = `
        <div class="d-flex flex-wrap justify-content-between align-items-start gap-2 mb-2">
            <div>
                <div class="fw-bold text-dark">${routeText}</div>
                <div class="small text-muted">Mã vé <strong class="font-monospace">${escapeHtml(tk.ticketCode)}</strong> · Ghế <strong>${escapeHtml(tk.seatNumber)}</strong> · Khởi hành ${formatDateTime(tk.trip?.departureTime)}</div>
            </div>
            <span class="badge ${preview.refundPercentage === 100 ? 'bg-success' : preview.refundPercentage === 70 ? 'bg-warning text-dark' : 'bg-secondary'}">
                ${preview.requiresRefundAccount ? `Hoàn ${preview.refundPercentage}%` : 'Chưa thanh toán'}
            </span>
        </div>
        <div class="small text-primary mb-2"><i class="bi bi-clock-history me-1"></i>${escapeHtml(preview.policySummary)}</div>
        <hr class="my-2">
        <div class="d-flex justify-content-between small text-muted">
            <span>Giá vé gốc</span>
            <span class="fw-semibold">${formatMoney(preview.originalPrice)}</span>
        </div>
        ${feeRow}
        <div class="d-flex justify-content-between align-items-center mt-2 pt-2 border-top">
            <span class="fw-bold text-dark">Số tiền dự kiến hoàn</span>
            <span class="fs-4 fw-bold text-success">${formatMoney(preview.refundAmount)}</span>
        </div>`;

    $('refundBankSection').classList.toggle('d-none', !preview.requiresRefundAccount);
    $('cancelPendingNotice').classList.toggle('d-none', preview.requiresRefundAccount);
}

async function openCancelModal(ticketId, preserveInputs = false) {
    activeTicketId = String(ticketId);
    activePreview = null;
    const tk = ticketsById[activeTicketId];
    if (!tk) return;

    if (!preserveInputs) {
        showCancelModalError('');
        $('refundBankName').value = '';
        $('refundAccountNumber').value = '';
        $('refundAccountHolder').value = '';
        $('cancelReason').value = '';
    }
    $('cancelBlockedBox').classList.add('d-none');
    $('cancelAllowedBox').classList.add('d-none');
    $('cancelModalLoading').classList.remove('d-none');
    $('btnConfirmCancel').disabled = true;

    cancelModal.show();

    try {
        const data = await gql(`query($id: ID!) { previewCancelTicket(ticketId: $id) {
            ticketId ticketCode canCancel blockReason paymentStatus hoursBeforeDeparture
            originalPrice refundPercentage feePercentage refundAmount feeAmount
            requiresRefundAccount policySummary
        } }`, { id: activeTicketId });
        renderCancelPreview(tk, data.previewCancelTicket);
    } catch (error) {
        $('cancelModalLoading').classList.add('d-none');
        showCancelModalError(error.message);
        $('btnConfirmCancel').disabled = true;
    }
}

function paintStars(value) {
    rating = value;
    document.querySelectorAll('#starPicker button').forEach((b) => b.classList.toggle('is-active', Number(b.dataset.value) <= value));
    $('starLabel').textContent = `${value} sao — ${STAR_LABELS[value]}`;
}

function setETicketModalStatus(type, message) {
    const box = $('eTicketModalStatus');
    if (!message) {
        box.className = 'alert small d-none';
        box.textContent = '';
        return;
    }
    box.className = `alert alert-${type} small`;
    box.textContent = message;
}

function updateResendButtonState() {
    const btn = $('btnResendEmail');
    if (!activeETicket) {
        btn.disabled = true;
        return;
    }
    const until = resendCooldownUntil.get(String(activeETicket.id)) ?? 0;
    const remainingSec = Math.ceil((until - Date.now()) / 1000);
    if (remainingSec > 0) {
        btn.disabled = true;
        btn.innerHTML = `<i class="bi bi-hourglass-split me-1"></i>Gửi lại sau ${remainingSec}s`;
    } else {
        btn.disabled = false;
        btn.innerHTML = '<i class="bi bi-envelope-arrow-up me-1"></i>Gửi lại email vé';
        if (resendCountdownTimer) {
            clearInterval(resendCountdownTimer);
            resendCountdownTimer = null;
        }
    }
}

function startResendCountdown(ticketId, seconds = 60) {
    resendCooldownUntil.set(String(ticketId), Date.now() + seconds * 1000);
    updateResendButtonState();
    if (resendCountdownTimer) clearInterval(resendCountdownTimer);
    resendCountdownTimer = setInterval(updateResendButtonState, 1000);
}

function openETicketModal(ticketId) {
    const tk = ticketsById[String(ticketId)];
    if (!tk || !isQrEligible(tk)) return;
    activeETicket = tk;
    setETicketModalStatus('', '');
    $('eTicketModalBody').innerHTML = renderETicketCardsHtml([tk]);
    updateResendButtonState();
    eTicketModal.show();
}

$('ticketsBody').addEventListener('click', (event) => {
    const button = event.target.closest('button[data-action]');
    if (!button) return;
    const action = button.dataset.action;

    if (action === 'qr') {
        openETicketModal(button.dataset.id);
    } else if (action === 'cancel') {
        openCancelModal(button.dataset.id);
    } else if (action === 'review') {
        activeTicketId = button.dataset.id;
        $('reviewComment').value = '';
        paintStars(5);
        reviewModal.show();
    }
});

$('btnPrintTicket').addEventListener('click', () => {
    if (activeETicket) printETickets([activeETicket]);
});

$('btnResendEmail').addEventListener('click', async () => {
    if (!activeETicket) return;
    const btn = $('btnResendEmail');
    btn.disabled = true;
    setETicketModalStatus('', '');
    try {
        await gql('mutation($id: ID!) { resendTicketEmail(ticketId: $id) }', { id: activeETicket.id });
        const target = activeETicket.passengerEmail ? ` tới ${activeETicket.passengerEmail}` : '';
        setETicketModalStatus('success', `Đã gửi lại email vé điện tử${target}. Vui lòng kiểm tra hộp thư đến hoặc thư mục Spam.`);
        startResendCountdown(activeETicket.id, 60);
    } catch (error) {
        setETicketModalStatus('danger', error.message);
        updateResendButtonState();
    }
});

$('eTicketModal').addEventListener('hidden.bs.modal', () => {
    if (resendCountdownTimer) {
        clearInterval(resendCountdownTimer);
        resendCountdownTimer = null;
    }
});

$('btnConfirmCancel').addEventListener('click', async () => {
    if (!activePreview || !activePreview.canCancel) return;
    showCancelModalError('');

    const reason = $('cancelReason').value.trim();
    const input = {
        reason: reason || null,
        expectedRefundPercentage: activePreview.refundPercentage,
    };

    if (activePreview.requiresRefundAccount) {
        const bankName = $('refundBankName').value.trim();
        const accountNumber = normalizeAccountNumber($('refundAccountNumber').value);
        const accountHolder = $('refundAccountHolder').value.trim();
        const errors = validateRefundBankInput({
            refundBankName: bankName,
            refundAccountNumber: accountNumber,
            refundAccountHolder: accountHolder,
            reason,
        });
        if (errors.length) {
            showCancelModalError(errors[0]);
            return;
        }
        input.refundBankName = bankName;
        input.refundAccountNumber = accountNumber;
        input.refundAccountHolder = accountHolder;
    } else {
        const reasonErr = validateCancelReason(reason);
        if (reasonErr) {
            showCancelModalError(reasonErr);
            return;
        }
    }

    const btn = $('btnConfirmCancel');
    btn.disabled = true;

    try {
        const data = await gql(`mutation($id: ID!, $in: CancelTicketInput) {
            cancelMyTicket(ticketId: $id, input: $in) { ticketCode paymentStatus refundAmount }
        }`, { id: activeTicketId, in: input });
        cancelModal.hide();
        const cancelled = data.cancelMyTicket;
        const message = cancelled.paymentStatus === 'REFUND_PENDING'
            ? `Đã hủy vé ${cancelled.ticketCode} thành công và mở lại ghế trống. Số tiền hoàn ${formatMoney(cancelled.refundAmount)} đang ở trạng thái Chờ hoàn tiền.`
            : `Đã hủy vé ${cancelled.ticketCode} thành công và mở lại ghế trống (mức hoàn 0 đ).`;
        showAlert(flashBox, 'success', message);
        load();
    } catch (error) {
        showCancelModalError(error.message);
        // Nếu bậc hoàn tiền thay đổi trong lúc khách mở hộp thoại (FR-008), tự làm mới preview để khách xác nhận lại
        if (String(error.message || '').includes('Mức hoàn tiền đã thay đổi')) {
            await openCancelModal(activeTicketId, true);
        } else {
            btn.disabled = false;
        }
    }
});

$('starPicker').addEventListener('click', (event) => {
    const star = event.target.closest('button[data-value]');
    if (star) paintStars(Number(star.dataset.value));
});

$('btnSubmitReview').addEventListener('click', async () => {
    reviewModal.hide();
    try {
        await gql('mutation($id: ID!, $r: Int!, $c: String) { submitReview(ticketId: $id, rating: $r, comment: $c) { id } }', {
            id: activeTicketId, r: rating, c: $('reviewComment').value.trim() || null,
        });
        showAlert(flashBox, 'success', 'Cảm ơn bạn đã đánh giá chuyến đi!');
        load();
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
    }
});

if (user) {
    showReturnPrompt();
    load();
}
