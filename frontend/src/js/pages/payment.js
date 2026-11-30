import { gql } from '../api.js';
import { requireRole } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, setFlash, showAlert } from '../flash.js';
import { formatDateTime, formatMoney, queryParam } from '../format.js';

const user = requireRole();
renderNavbar('my-tickets');
const $ = (id) => document.getElementById(id);
const flashBox = $('flash');
renderFlash(flashBox);

const paymentRef = queryParam('ref');
let tripId = null;

function startCountdown(seconds) {
    let remaining = seconds;
    const badge = $('countdownBadge');
    const tick = () => {
        badge.textContent = `${String(Math.floor(remaining / 60)).padStart(2, '0')}:${String(remaining % 60).padStart(2, '0')}`;
        badge.classList.toggle('is-urgent', remaining > 0 && remaining <= 60);
        if (remaining <= 0) {
            clearInterval(timer);
            setFlash('danger', 'Đã hết 10 phút giữ ghế. Vui lòng chọn ghế lại!');
            window.location.href = tripId ? `seat-selection.html?tripId=${tripId}` : 'index.html';
            return;
        }
        remaining -= 1;
    };
    const timer = setInterval(tick, 1000);
    tick();
}

async function load() {
    const data = await gql(`query($ref: String!) {
        paymentOrder(paymentRef: $ref) {
            paymentRef status seatList totalAmount remainingSeconds
            subtotalAmount discountAmount couponCode
            tickets { passengerName passengerPhone passengerEmail }
            trip { id departureTime route { departure destination } bus { busName licensePlate } }
        }
    }`, { ref: paymentRef });
    const order = data.paymentOrder;
    tripId = order.trip?.id;

    if (order.status === 'BOOKED') {
        setFlash('success', `Đơn hàng ${paymentRef} đã được thanh toán!`);
        window.location.href = 'my-tickets.html';
        return;
    }
    if (order.status === 'CANCELLED') {
        setFlash('danger', `Đơn hàng ${paymentRef} đã bị hủy hoặc hết thời gian giữ ghế!`);
        window.location.href = tripId ? `seat-selection.html?tripId=${tripId}` : 'index.html';
        return;
    }

    const first = order.tickets[0];
    $('paymentRef').textContent = order.paymentRef;
    $('passengerName').textContent = first.passengerName;
    $('passengerPhone').textContent = first.passengerPhone;
    $('passengerEmail').textContent = first.passengerEmail ?? '';
    $('tripRoute').textContent = order.trip?.route ? `${order.trip.route.departure} ➔ ${order.trip.route.destination}` : '';
    $('tripBus').textContent = order.trip?.bus ? `${order.trip.bus.busName} (${order.trip.bus.licensePlate})` : '';
    $('tripTime').textContent = formatDateTime(order.trip?.departureTime);
    $('seatList').textContent = order.seatList;
    $('seatListTop').textContent = order.seatList;
    $('totalAmount').textContent = formatMoney(order.totalAmount);
    if ($('subtotalAmount')) $('subtotalAmount').textContent = formatMoney(order.subtotalAmount);
    if ($('discountAmount')) $('discountAmount').textContent = order.discountAmount > 0
        ? `-${formatMoney(order.discountAmount)}${order.couponCode ? ` (${order.couponCode})` : ''}` : '0 đ';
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
    if (!confirm('Hủy giao dịch sẽ nhả lại các ghế đang giữ. Bạn chắc chắn muốn hủy?')) return;
    try {
        await gql('mutation($ref: String!) { cancelPendingPayment(paymentRef: $ref) }', { ref: paymentRef });
        sessionStorage.removeItem('sgu_return_trip');
        setFlash('warning', 'Bạn đã hủy giao dịch thanh toán. Ghế đã được mở lại.');
        window.location.href = tripId ? `seat-selection.html?tripId=${tripId}` : 'index.html';
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
    }
});

if (user) {
    if (!paymentRef) {
        window.location.href = 'my-tickets.html';
    } else {
        load().catch((error) => {
            if (error.redirecting) return; // đang về trang đăng nhập, giữ ?next= trỏ lại đơn này
            setFlash('danger', error.message);
            window.location.href = 'my-tickets.html';
        });
    }
}
