import { gql } from '../api.js';
import { requireRole } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, setFlash, showAlert } from '../flash.js';
import { escapeHtml, formatDateTime, formatMoney, queryParam } from '../format.js';

const user = requireRole();
renderNavbar('my-tickets');
const $ = (id) => document.getElementById(id);
const flashBox = $('flash');
renderFlash(flashBox);

const paymentRef = queryParam('ref');
let soleTripId = null;

function startCountdown(seconds) {
    let remaining = seconds;
    const badge = $('countdownBadge');
    const tick = () => {
        badge.textContent = `${String(Math.floor(remaining / 60)).padStart(2, '0')}:${String(remaining % 60).padStart(2, '0')}`;
        badge.classList.toggle('is-urgent', remaining > 0 && remaining <= 60);
        if (remaining <= 0) {
            clearInterval(timer);
            setFlash('danger', 'Đã hết 10 phút giữ ghế. Vui lòng chọn ghế lại!');
            window.location.href = soleTripId ? `seat-selection.html?tripId=${soleTripId}` : 'index.html';
            return;
        }
        remaining -= 1;
    };
    const timer = setInterval(tick, 1000);
    tick();
}

function tripLegHtml(trip, seats) {
    const route = trip?.route ? `${escapeHtml(trip.route.departure)} ➔ ${escapeHtml(trip.route.destination)}` : '';
    const bus = trip?.bus ? `${escapeHtml(trip.bus.busName)} (${escapeHtml(trip.bus.licensePlate)})` : '';
    const seatPills = seats.map((s) => `<span class="seat-pill me-1">${escapeHtml(s)}</span>`).join('');
    return `<div class="surface-subtle p-3 mb-2">
        <div class="fw-bold text-primary mb-1">${route}</div>
        <div class="small text-muted mb-1"><i class="bi bi-bus-front me-1"></i>${bus}</div>
        <div class="small text-muted mb-2"><i class="bi bi-clock me-1"></i>Khởi hành: <strong class="text-dark tabular-nums">${formatDateTime(trip?.departureTime)}</strong></div>
        <div class="small text-muted d-flex align-items-center flex-wrap gap-1"><span>Ghế:</span>${seatPills}</div>
    </div>`;
}

async function load() {
    const data = await gql(`query($ref: String!) {
        paymentOrder(paymentRef: $ref) {
            paymentRef status seatList subtotalAmount discountAmount totalAmount couponCode remainingSeconds
            tickets { passengerName passengerPhone passengerEmail seatNumber
                trip { id departureTime route { departure destination } bus { busName licensePlate } } }
        }
    }`, { ref: paymentRef });
    const order = data.paymentOrder;
    const tripIds = [...new Set(order.tickets.map((t) => t.trip?.id).filter(Boolean))];
    soleTripId = tripIds.length === 1 ? tripIds[0] : null;

    if (order.status === 'BOOKED') {
        setFlash('success', `Đơn hàng ${paymentRef} đã được thanh toán!`);
        window.location.href = 'my-tickets.html';
        return;
    }
    if (order.status === 'CANCELLED') {
        setFlash('danger', `Đơn hàng ${paymentRef} đã bị hủy hoặc hết thời gian giữ ghế!`);
        window.location.href = soleTripId ? `seat-selection.html?tripId=${soleTripId}` : 'index.html';
        return;
    }

    const first = order.tickets[0];
    $('paymentRef').textContent = order.paymentRef;
    $('passengerName').textContent = first.passengerName;
    $('passengerPhone').textContent = first.passengerPhone;
    $('passengerEmail').textContent = first.passengerEmail || '—';

    $('roundTripBanner').classList.toggle('d-none', tripIds.length <= 1);

    const seatsByTrip = new Map();
    order.tickets.forEach((t) => {
        const id = t.trip?.id;
        if (!seatsByTrip.has(id)) seatsByTrip.set(id, { trip: t.trip, seats: [] });
        seatsByTrip.get(id).seats.push(t.seatNumber);
    });
    const sortedLegs = [...seatsByTrip.values()]
        .sort((a, b) => new Date(a.trip?.departureTime ?? 0) - new Date(b.trip?.departureTime ?? 0));
    $('tripLegsContainer').innerHTML = sortedLegs
        .map((leg) => tripLegHtml(leg.trip, leg.seats))
        .join('');

    $('seatListTop').textContent = sortedLegs.length > 1
        ? `Đi: ${sortedLegs[0].seats.join(', ')} · Về: ${sortedLegs[1].seats.join(', ')}`
        : order.seatList;
    $('subtotalAmount').textContent = formatMoney(order.subtotalAmount);
    $('discountAmount').textContent = order.discountAmount > 0
        ? `-${formatMoney(order.discountAmount)}${order.couponCode ? ` (${order.couponCode})` : ''}`
        : '0 đ';
    $('totalAmount').textContent = formatMoney(order.totalAmount);

    const couponInput = $('appliedCouponInput');
    const couponBadge = $('appliedCouponBadge');
    if (couponInput && couponBadge) {
        if (order.couponCode) {
            couponInput.value = order.couponCode;
            couponBadge.textContent = 'Đã áp dụng';
            couponBadge.className = 'input-group-text fw-bold text-success bg-success-subtle border-success-subtle';
        } else {
            couponInput.value = 'Không áp dụng mã';
            couponBadge.textContent = '0 đ';
            couponBadge.className = 'input-group-text fw-semibold text-muted';
        }
    }

    startCountdown(order.remainingSeconds);
}

$('btnVnPay').addEventListener('click', async () => {
    const button = $('btnVnPay');
    button.disabled = true;
    const bankCode = document.querySelector('input[name="vnpBankCode"]:checked')?.value || null;
    try {
        const data = await gql('mutation($ref: String!, $bank: String) { createVnPayUrl(paymentRef: $ref, bankCode: $bank) }', {
            ref: paymentRef,
            bank: bankCode,
        });
        window.location.href = data.createVnPayUrl;
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
        button.disabled = false;
    }
});

$('btnCancel').addEventListener('click', async () => {
    const cancelBtn = $('btnCancel');
    if (cancelBtn.disabled) return;
    if (!confirm('Hủy giao dịch sẽ nhả lại các ghế đang giữ. Bạn chắc chắn muốn hủy?')) return;
    cancelBtn.disabled = true;
    $('btnVnPay').disabled = true;
    try {
        await gql('mutation($ref: String!) { cancelPendingPayment(paymentRef: $ref) }', { ref: paymentRef });
        setFlash('warning', 'Bạn đã hủy giao dịch thanh toán. Ghế đã được mở lại.');
        window.location.href = soleTripId ? `seat-selection.html?tripId=${soleTripId}` : 'index.html';
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
        cancelBtn.disabled = false;
        $('btnVnPay').disabled = false;
    }
});

if (user) {
    if (!paymentRef) {
        window.location.href = 'my-tickets.html';
    } else {
        load().catch((error) => {
            if (error.redirecting) return;
            setFlash('danger', error.message);
            window.location.href = 'my-tickets.html';
        });
    }
}
