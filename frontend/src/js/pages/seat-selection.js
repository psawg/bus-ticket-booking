import { gql } from '../api.js';
import { requireRole } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, setFlash, showAlert } from '../flash.js';
import { busImage, escapeHtml, formatDateTime, formatMoney, queryParam, seatsLabel } from '../format.js';

// Vé khứ hồi: chọn ghế chiều đi xong thì giữ tạm số ghế đã chọn ở đây để nối sang chọn chuyến về
// ngay lập tức (chưa đặt vé thật ở bước này) — chọn ghế chiều về xong mới đặt vé CẢ 2 CHIỀU trong 1 giao dịch,
// 1 mã thanh toán, 1 lần thanh toán VNPay duy nhất cho cả đi lẫn về.
const OUTBOUND_BOOKING_KEY = 'sgu_outbound_booking';

const user = requireRole();
renderNavbar('home');
const $ = (id) => document.getElementById(id);
const flashBox = $('flash');
renderFlash(flashBox);

const tripId = queryParam('tripId');
// Đang ở bước chọn ghế CHIỀU ĐI của vé khứ hồi: chọn ghế xong sẽ sang trang chủ để chọn CHUYẾN VỀ
// (tìm theo tiêu chí đảo chiều đi/đến + ngày về này), rồi mới tới chọn ghế chiều về
const roundTrip = queryParam('roundTrip') === '1';
const returnDep = queryParam('returnDep');
const returnDest = queryParam('returnDest');
const returnDate = queryParam('returnDate');
// Đang ở bước chọn ghế CHIỀU VỀ của vé khứ hồi: chiều đi (id này) đã chọn ghế xong, lưu tạm trong sessionStorage
const outboundTripId = queryParam('outboundTripId');
const selected = new Set();
let unitPrice = 0;

function seatButton(code, booked) {
    return `<button type="button" data-seat="${escapeHtml(code)}" class="btn seat-btn ${booked ? 'btn-secondary opacity-50' : 'btn-outline-primary bg-white available-seat'}" ${booked ? 'disabled' : ''}>${escapeHtml(code)}</button>`;
}

function updateSummary() {
    const seats = [...selected];
    $('selectedSeatsDisplay').textContent = seatsLabel(seats);
    $('totalPriceDisplay').textContent = formatMoney(seats.length * unitPrice);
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
            btn.classList.remove('btn-outline-primary', 'bg-white', 'available-seat', 'selected');
            btn.classList.add('btn-secondary', 'opacity-50');
        } else {
            btn.disabled = false;
            btn.classList.remove('btn-secondary', 'opacity-50');
            btn.classList.add('btn-outline-primary', 'bg-white', 'available-seat');
        }
    });
    if (stolen.length) {
        $('seatLiveAlert').innerHTML = `<i class="bi bi-exclamation-triangle-fill me-2"></i>Ghế <b>${stolen.map(escapeHtml).join(', ')}</b> vừa có hành khách khác đặt hoặc đang giữ. Vui lòng chọn ghế trống khác!`;
        $('seatLiveAlert').classList.remove('d-none');
    }
    updateSummary();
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

// Vé khứ hồi: báo cho khách biết đang ở bước nào (chiều đi sắp qua chọn chiều về, hay đang ở chiều về)
function readOutboundBooking() {
    try {
        return JSON.parse(sessionStorage.getItem(OUTBOUND_BOOKING_KEY) ?? 'null');
    } catch {
        return null;
    }
}

function showRoundTripBanner() {
    if (roundTrip) {
        $('returnTripBanner').innerHTML = '<i class="bi bi-arrow-repeat me-2"></i>Vé khứ hồi: chọn ghế chiều đi xong, bạn sẽ chọn chuyến về ngay, rồi mới thanh toán.';
        $('returnTripBanner').classList.remove('d-none');
    } else if (outboundTripId) {
        $('returnTripBanner').innerHTML = '<i class="bi bi-arrow-repeat me-2"></i>Vé khứ hồi: đây là bước chọn ghế <strong>chiều về</strong> — chiều đi đã chọn ghế xong, chọn xong chiều về sẽ thanh toán <strong>1 lần cho cả 2 chiều</strong>.';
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
    updateSummary();
});

$('btnRefreshSeats').addEventListener('click', () => refreshSeats(true));

async function bookCurrentTrip(forTripId, seats, passenger) {
    const data = await gql(`mutation($tripId: ID!, $in: BookingInput!) { bookSeats(tripId: $tripId, input: $in) { paymentRef } }`, {
        tripId: forTripId,
        in: { ...passenger, seats },
    });
    return data.bookSeats.paymentRef;
}

// Vé khứ hồi: đặt CẢ 2 chiều trong 1 giao dịch — 1 mã thanh toán, 1 lần thanh toán VNPay cho cả đi lẫn về
async function bookRoundTripSeats(outboundSeats, returnSeats, passenger) {
    const data = await gql(`mutation($in: RoundTripBookingInput!) { bookRoundTripSeats(input: $in) { paymentRef } }`, {
        in: {
            ...passenger,
            outboundTripId,
            outboundSeats,
            returnTripId: tripId,
            returnSeats,
        },
    });
    return data.bookRoundTripSeats.paymentRef;
}

$('bookingForm').addEventListener('submit', async (event) => {
    event.preventDefault();
    const button = $('submitBookingBtn');
    button.disabled = true;
    const passenger = {
        passengerName: $('passengerName').value.trim(),
        passengerPhone: $('passengerPhone').value.trim(),
        passengerEmail: $('passengerEmail').value.trim(),
    };
    const seats = [...selected];

    // Bước chọn ghế CHIỀU ĐI của vé khứ hồi: chưa đặt vé thật, chỉ lưu tạm rồi chuyển sang chọn CHUYẾN VỀ
    if (roundTrip) {
        sessionStorage.setItem(OUTBOUND_BOOKING_KEY, JSON.stringify({ tripId, seats, passenger }));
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
            // Bước chọn ghế CHIỀU VỀ: giờ mới đặt vé thật cho CẢ 2 chiều trong 1 giao dịch —
            // nếu chiều về vừa hết ghế, cả chiều đi cũng không bị giữ dở dang (rollback ở backend).
            const outboundBooking = readOutboundBooking();
            if (!outboundBooking || outboundBooking.tripId !== outboundTripId) {
                setFlash('danger', 'Phiên đặt vé khứ hồi đã hết hạn, vui lòng chọn lại từ đầu.');
                window.location.href = 'index.html';
                return;
            }
            const paymentRef = await bookRoundTripSeats(outboundBooking.seats, seats, passenger);
            sessionStorage.removeItem(OUTBOUND_BOOKING_KEY);
            window.location.href = `payment.html?ref=${encodeURIComponent(paymentRef)}`;
        } else {
            // Vé một chiều: giữ nguyên hành vi cũ
            const paymentRef = await bookCurrentTrip(tripId, seats, passenger);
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
