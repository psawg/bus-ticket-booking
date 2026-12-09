import { gql } from '../api.js';
import { requireRole } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, setFlash, showAlert } from '../flash.js';
import { busImage, escapeHtml, formatDateTime, formatMoney, queryParam, seatsLabel } from '../format.js';

const OUTBOUND_BOOKING_KEY = 'sgu_outbound_booking';

const user = requireRole();
renderNavbar('home');
const $ = (id) => document.getElementById(id);
const flashBox = $('flash');
renderFlash(flashBox);

const tripId = queryParam('tripId');
const roundTrip = queryParam('roundTrip') === '1';
const returnDep = queryParam('returnDep');
const returnDest = queryParam('returnDest');
const returnDate = queryParam('returnDate');
const outboundTripId = queryParam('outboundTripId');
const selected = new Set();
let unitPrice = 0;
let outboundSubtotal = 0;
let discountPreview = 0;

function seatButton(code, booked) {
    return `<button type="button" data-seat="${escapeHtml(code)}" class="btn seat-btn ${booked ? 'seat-booked' : 'available-seat'}" ${booked ? 'disabled' : ''}>${escapeHtml(code)}</button>`;
}

function currentOrderSubtotal() {
    return outboundSubtotal + selected.size * unitPrice;
}

function renderSelectedSeatPills(seats) {
    if (!seats.length) {
        return `<span class="text-muted small fw-normal">${escapeHtml(seatsLabel(seats))}</span>`;
    }
    const sorted = [...seats].sort();
    const pills = sorted.map((s) => `<span class="seat-pill me-1 mb-1">${escapeHtml(s)}</span>`).join('');
    return `<div class="d-inline-flex flex-wrap justify-content-end align-items-center">${pills}<span class="small text-muted fw-semibold ms-1 tabular-nums">(${sorted.length} ghế)</span></div>`;
}

function updateSummary() {
    const seats = [...selected];
    $('selectedSeatsDisplay').innerHTML = renderSelectedSeatPills(seats);
    $('discountDisplay').textContent = discountPreview ? `-${formatMoney(discountPreview)}` : '0 đ';
    const rawTotal = seats.length ? currentOrderSubtotal() : outboundSubtotal;
    $('totalPriceDisplay').textContent = formatMoney(Math.max(0, rawTotal - discountPreview));
    $('submitBookingBtn').disabled = seats.length === 0;
}

function applySeatStatus(availableSeats, bookedSeats) {
    const booked = new Set(bookedSeats ?? []);
    const stolen = [];
    $('availableCountBadge').textContent = `Còn trống ${availableSeats} ghế`;
    document.querySelectorAll('.seat-btn').forEach((btn) => {
        const code = btn.dataset.seat;
        if (booked.has(code)) {
            if (selected.delete(code)) stolen.push(code);
            btn.disabled = true;
            btn.classList.remove('available-seat', 'selected');
            btn.classList.add('seat-booked');
        } else {
            btn.disabled = false;
            btn.classList.remove('seat-booked');
            btn.classList.add('available-seat');
            if (selected.has(code)) btn.classList.add('selected');
        }
    });
    if (stolen.length) {
        $('seatLiveAlert').innerHTML = `<i class="bi bi-exclamation-triangle-fill me-2"></i>Ghế <b>${stolen.map(escapeHtml).join(', ')}</b> vừa có hành khách khác đặt hoặc đang giữ. Vui lòng chọn ghế trống khác!`;
        $('seatLiveAlert').classList.remove('d-none');
    }
    updateSummary();
}

function clearCouponPreview(message = '') {
    discountPreview = 0;
    if (message) {
        $('couponFeedback').className = 'small mt-1 text-muted';
        $('couponFeedback').textContent = message;
    } else {
        $('couponFeedback').textContent = '';
    }
    updateSummary();
}

function readOutboundBooking() {
    try {
        return JSON.parse(sessionStorage.getItem(OUTBOUND_BOOKING_KEY) ?? 'null');
    } catch {
        return null;
    }
}

async function loadTrip() {
    const data = await gql(`query($id: ID!) {
        tripById(id: $id) {
            id departureTime price availableSeats bookedSeats seatLayout { rowA rowB }
            bus { busName licensePlate } route { departure destination }
        }
    }`, { id: tripId });
    const trip = data.tripById;
    if (!trip) {
        setFlash('danger', 'Không tìm thấy chuyến xe!');
        window.location.href = 'index.html';
        return;
    }
    unitPrice = Number(trip.price);

    if (outboundTripId) {
        const outboundBooking = readOutboundBooking();
        if (!outboundBooking || String(outboundBooking.tripId) !== String(outboundTripId)) {
            setFlash('danger', 'Phiên đặt vé khứ hồi đã hết hạn, vui lòng chọn lại từ đầu.');
            window.location.href = 'index.html';
            return;
        }
        const outData = await gql('query($id: ID!) { tripById(id: $id) { id price route { departure destination } } }', { id: outboundTripId });
        if (!outData.tripById) {
            setFlash('danger', 'Không tìm thấy thông tin chuyến đi ban đầu!');
            window.location.href = 'index.html';
            return;
        }
        outboundSubtotal = (outboundBooking.seats?.length ?? 0) * Number(outData.tripById.price ?? 0);
        if (outboundBooking.passenger) {
            $('passengerName').value = outboundBooking.passenger.passengerName || $('passengerName').value;
            $('passengerPhone').value = outboundBooking.passenger.passengerPhone || $('passengerPhone').value;
            $('passengerEmail').value = outboundBooking.passenger.passengerEmail || $('passengerEmail').value;
        }
    }

    $('tripRoute').textContent = trip.route ? `${trip.route.departure} ➔ ${trip.route.destination}` : '';
    $('tripBus').textContent = trip.bus ? `${trip.bus.busName} (${trip.bus.licensePlate})` : '';
    $('tripTime').textContent = formatDateTime(trip.departureTime);
    $('tripPrice').textContent = formatMoney(trip.price);
    $('busImage').src = busImage(trip.bus?.busName);

    const booked = new Set(trip.bookedSeats ?? []);
    $('rowA').innerHTML = trip.seatLayout.rowA.map((s) => seatButton(s, booked.has(s))).join('');
    $('rowB').innerHTML = trip.seatLayout.rowB.map((s) => seatButton(s, booked.has(s))).join('');
    applySeatStatus(trip.availableSeats, trip.bookedSeats);
}

function showRoundTripBanner() {
    if (roundTrip) {
        $('returnTripBanner').innerHTML = '<i class="bi bi-arrow-repeat me-2"></i>Vé khứ hồi: chọn ghế chiều đi xong, bạn sẽ chọn chuyến về ngay, rồi áp mã khuyến mãi (nếu có) và thanh toán 1 lần.';
        $('returnTripBanner').classList.remove('d-none');
        $('couponSection')?.classList.add('d-none');
        $('submitBookingBtn').innerHTML = '<i class="bi bi-arrow-right-circle me-1"></i>Tiếp Tục Chọn Chuyến Về';
    } else if (outboundTripId) {
        const outboundBooking = readOutboundBooking();
        const outboundSeatsText = outboundBooking?.seats?.length ? ` (Chiều đi đã chọn ghế: <strong>${escapeHtml(outboundBooking.seats.join(', '))}</strong>)` : '';
        $('returnTripBanner').innerHTML = `<i class="bi bi-arrow-repeat me-2"></i>Vé khứ hồi: đây là bước chọn ghế <strong>chiều về</strong>${outboundSeatsText} — tổng thanh toán và mã khuyến mãi sẽ tính gộp cho <strong>cả 2 chiều</strong>.`;
        $('returnTripBanner').classList.remove('d-none');
    }
}

async function refreshSeats(manual) {
    const button = $('btnRefreshSeats');
    if (manual) {
        button.disabled = true;
        button.innerHTML = '<span class="spinner-border spinner-border-sm me-1"></span>Đang cập nhật';
    }
    try {
        const data = await gql('query($id: ID!) { tripById(id: $id) { availableSeats bookedSeats } }', { id: tripId });
        if (data.tripById) applySeatStatus(data.tripById.availableSeats, data.tripById.bookedSeats);
    } catch {
        // đồng bộ nền thất bại thì bỏ qua, lần sau thử lại
    } finally {
        if (manual) {
            button.disabled = false;
            button.innerHTML = '<i class="bi bi-arrow-repeat me-1"></i>Làm mới';
        }
    }
}

document.addEventListener('click', (event) => {
    const btn = event.target.closest('.seat-btn');
    if (!btn || btn.disabled) return;
    const code = btn.dataset.seat;
    if (selected.has(code)) {
        selected.delete(code);
        btn.classList.remove('selected');
    } else {
        selected.add(code);
        btn.classList.add('selected');
    }
    if (discountPreview) clearCouponPreview('Số ghế đã đổi, hãy áp dụng lại mã khuyến mãi.');
    updateSummary();
});

$('btnRefreshSeats').addEventListener('click', () => refreshSeats(true));

$('couponCode').addEventListener('input', () => {
    if (discountPreview) clearCouponPreview();
});

$('btnApplyCoupon').addEventListener('click', async () => {
    const code = $('couponCode').value.trim().toUpperCase();
    if (!code) return clearCouponPreview('Chưa nhập mã khuyến mãi.');
    if (!selected.size) return clearCouponPreview('Vui lòng chọn ghế trước khi áp dụng mã.');
    const button = $('btnApplyCoupon');
    button.disabled = true;
    try {
        const data = await gql('query($code: String!, $amount: Float!) { couponQuote(code: $code, amount: $amount) { discountAmount totalAmount message } }', {
            code,
            amount: currentOrderSubtotal(),
        });
        discountPreview = Number(data.couponQuote.discountAmount || 0);
        $('couponFeedback').className = 'small mt-1 text-success fw-medium';
        $('couponFeedback').textContent = data.couponQuote.message || 'Đã áp dụng mã.';
        updateSummary();
    } catch (error) {
        clearCouponPreview(error.message);
        $('couponFeedback').className = 'small mt-1 text-danger fw-medium';
    } finally {
        button.disabled = false;
    }
});

async function bookCurrentTrip(forTripId, seats, passenger, couponCode) {
    const data = await gql(`mutation($tripId: ID!, $in: BookingInput!) { bookSeats(tripId: $tripId, input: $in) { paymentRef } }`, {
        tripId: forTripId,
        in: { ...passenger, seats, couponCode },
    });
    return data.bookSeats.paymentRef;
}

async function bookRoundTripSeats(outboundSeats, returnSeats, passenger, couponCode) {
    const data = await gql(`mutation($in: RoundTripBookingInput!) { bookRoundTripSeats(input: $in) { paymentRef } }`, {
        in: {
            ...passenger,
            outboundTripId,
            outboundSeats,
            returnTripId: tripId,
            returnSeats,
            couponCode,
        },
    });
    return data.bookRoundTripSeats.paymentRef;
}

$('bookingForm').addEventListener('submit', async (event) => {
    event.preventDefault();
    const seats = [...selected];
    if (!seats.length) {
        showAlert(flashBox, 'warning', 'Vui lòng chọn ít nhất 1 ghế trên sơ đồ!');
        return;
    }
    const button = $('submitBookingBtn');
    button.disabled = true;
    const passenger = {
        passengerName: $('passengerName').value.trim(),
        passengerPhone: $('passengerPhone').value.trim(),
        passengerEmail: $('passengerEmail').value.trim(),
    };
    const couponCode = $('couponCode').value.trim().toUpperCase() || null;

    if (roundTrip) {
        sessionStorage.setItem(OUTBOUND_BOOKING_KEY, JSON.stringify({ tripId, seats, passenger, unitPrice }));
        const query = new URLSearchParams({
            pickReturnFor: tripId,
            returnDep: returnDep ?? '',
            returnDest: returnDest ?? '',
            returnDate: returnDate ?? '',
        });
        window.location.href = `index.html?${query.toString()}`;
        return;
    }

    try {
        if (outboundTripId) {
            const outboundBooking = readOutboundBooking();
            if (!outboundBooking || String(outboundBooking.tripId) !== String(outboundTripId)) {
                setFlash('danger', 'Phiên đặt vé khứ hồi đã hết hạn, vui lòng chọn lại từ đầu.');
                window.location.href = 'index.html';
                return;
            }
            const paymentRef = await bookRoundTripSeats(outboundBooking.seats, seats, passenger, couponCode);
            sessionStorage.removeItem(OUTBOUND_BOOKING_KEY);
            window.location.href = `payment.html?ref=${encodeURIComponent(paymentRef)}`;
        } else {
            const paymentRef = await bookCurrentTrip(tripId, seats, passenger, couponCode);
            window.location.href = `payment.html?ref=${encodeURIComponent(paymentRef)}`;
        }
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
        button.disabled = false;
        refreshSeats(false);
    }
});

if (user) {
    if (!tripId) {
        window.location.href = 'index.html';
    } else if (!/^\d+$/.test(tripId)) {
        setFlash('danger', 'Không tìm thấy chuyến xe!');
        window.location.href = 'index.html';
    } else {
        $('passengerName').value = user.fullName ?? '';
        $('passengerPhone').value = user.phone ?? '';
        $('passengerEmail').value = user.email ?? '';
        showRoundTripBanner();
        loadTrip().catch((error) => showAlert(flashBox, 'danger', error.message));
        setInterval(() => refreshSeats(false), 8000);
    }
}
