import { gql } from '../api.js';
import { requireRole } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, showAlert } from '../flash.js';
import { escapeHtml, formatDateTime, formatMoney, ticketStatusBadge } from '../format.js';

const RETURN_PROMPT_KEY = 'sgu_return_prompt';
const STAR_LABELS = { 1: 'Rất tệ', 2: 'Không hài lòng', 3: 'Bình thường', 4: 'Tốt', 5: 'Tuyệt vời' };

const user = requireRole();
renderNavbar('my-tickets');
const $ = (id) => document.getElementById(id);
const flashBox = $('flash');
renderFlash(flashBox);

const cancelModal = new bootstrap.Modal($('cancelModal'));
const reviewModal = new bootstrap.Modal($('reviewModal'));
let ticketsById = {};
let activeTicketId = null;
let rating = 5;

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

function actionCell(tk) {
    if (tk.status === 'PENDING_PAYMENT') {
        return `<div class="d-inline-flex gap-1">
            <a href="payment.html?ref=${encodeURIComponent(tk.paymentRef)}" class="btn btn-sm btn-primary fw-bold"><i class="bi bi-credit-card me-1"></i>Thanh toán tiếp</a>
            <button type="button" class="btn btn-sm btn-outline-danger" data-action="cancel-pending" data-ref="${escapeHtml(tk.paymentRef)}">Hủy</button>
        </div>`;
    }
    if (tk.status === 'BOOKED') {
        return `<button type="button" class="btn btn-sm btn-outline-danger fw-semibold" data-action="cancel" data-id="${tk.id}"><i class="bi bi-x-circle me-1"></i>Hủy vé</button>`;
    }
    if (tk.status === 'CHECKED_IN') {
        if (tk.review) {
            return `<div class="small text-accent fw-bold">${'<i class="bi bi-star-fill"></i>'.repeat(tk.review.rating)} <span class="text-muted">Đã đánh giá</span></div>`;
        }
        return `<button type="button" class="btn btn-sm btn-outline-warning fw-semibold" data-action="review" data-id="${tk.id}"><i class="bi bi-star me-1"></i>Đánh giá chuyến đi</button>`;
    }
    return '<span class="text-muted small">—</span>';
}

function row(tk) {
    const trip = tk.trip;
    return `<tr>
        <td class="ps-4 font-monospace fw-bold text-primary">${escapeHtml(tk.ticketCode)}</td>
        <td>
            <div class="fw-bold text-dark">${trip?.route ? `${escapeHtml(trip.route.departure)} ➔ ${escapeHtml(trip.route.destination)}` : ''}</div>
            <div class="small text-muted">${formatDateTime(trip?.departureTime)}</div>
        </td>
        <td>${trip?.bus ? `<span class="small fw-semibold">${escapeHtml(trip.bus.busName)}</span><br>
            <span class="badge bg-light text-dark border font-monospace">${escapeHtml(trip.bus.licensePlate)}</span>` : ''}</td>
        <td><span class="badge bg-dark fs-6">${escapeHtml(tk.seatNumber)}</span></td>
        <td><div class="fw-semibold">${escapeHtml(tk.passengerName)}</div><div class="small text-muted">${escapeHtml(tk.passengerPhone)}</div></td>
        <td class="fw-bold text-success">${formatMoney(tk.totalPrice)}</td>
        <td>${ticketStatusBadge(tk)}</td>
        <td class="text-end pe-4">${actionCell(tk)}</td>
    </tr>`;
}

async function load() {
    try {
        const data = await gql(`query { myTickets {
            id ticketCode seatNumber passengerName passengerPhone totalPrice status paymentStatus paymentRef
            review { rating }
            trip { departureTime route { departure destination } bus { busName licensePlate } }
        } }`);
        const tickets = data.myTickets ?? [];
        ticketsById = Object.fromEntries(tickets.map((t) => [t.id, t]));
        $('ticketsBody').innerHTML = tickets.length
            ? tickets.map(row).join('')
            : `<tr><td colspan="8" class="text-center py-5 text-muted">Bạn chưa đặt vé xe nào. <a href="index.html#danh-sach-chuyen" class="fw-bold text-decoration-none">Chọn chuyến xe ngay</a></td></tr>`;
    } catch (error) {
        $('ticketsBody').innerHTML = '';
        showAlert(flashBox, 'danger', error.message);
    }
}

function paintStars(value) {
    rating = value;
    document.querySelectorAll('#starPicker button').forEach((b) => b.classList.toggle('is-active', Number(b.dataset.value) <= value));
    $('starLabel').textContent = `${value} sao — ${STAR_LABELS[value]}`;
}

$('ticketsBody').addEventListener('click', async (event) => {
    const button = event.target.closest('button[data-action]');
    if (!button) return;
    const action = button.dataset.action;

    if (action === 'cancel-pending') {
        if (!confirm('Hủy giữ chỗ và mở lại ghế này?')) return;
        try {
            await gql('mutation($ref: String!) { cancelPendingPayment(paymentRef: $ref) }', { ref: button.dataset.ref });
            showAlert(flashBox, 'success', 'Đã hủy giữ chỗ. Ghế đã được mở lại trên hệ thống.');
            load();
        } catch (error) {
            showAlert(flashBox, 'danger', error.message);
        }
    } else if (action === 'cancel') {
        activeTicketId = button.dataset.id;
        const tk = ticketsById[activeTicketId];
        $('cancelSummary').innerHTML = `
            <div class="fw-bold text-dark">${tk.trip?.route ? `${escapeHtml(tk.trip.route.departure)} ➔ ${escapeHtml(tk.trip.route.destination)}` : ''}</div>
            <div class="small text-muted">${formatDateTime(tk.trip?.departureTime)}</div>
            <div class="small text-muted mt-1">Ghế <strong>${escapeHtml(tk.seatNumber)}</strong> · <strong>${formatMoney(tk.totalPrice)}</strong></div>`;
        cancelModal.show();
    } else if (action === 'review') {
        activeTicketId = button.dataset.id;
        $('reviewComment').value = '';
        paintStars(5);
        reviewModal.show();
    }
});

$('btnConfirmCancel').addEventListener('click', async () => {
    cancelModal.hide();
    try {
        const data = await gql('mutation($id: ID!) { cancelMyTicket(ticketId: $id) { paymentStatus } }', { id: activeTicketId });
        const message = data.cancelMyTicket.paymentStatus === 'REFUND_PENDING'
            ? 'Đã hủy vé thành công. Vé đã thanh toán trước đó nên đang chờ hoàn tiền — bộ phận vận hành sẽ chuyển khoản lại cho bạn sớm.'
            : 'Đã hủy vé thành công. Ghế đã được mở lại trên hệ thống.';
        showAlert(flashBox, 'success', message);
        load();
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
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
