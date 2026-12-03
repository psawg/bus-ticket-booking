import { gql } from '../api.js';
import { getUser } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, showAlert } from '../flash.js';
import {
    buildReturnPrecheckVars,
    busImage,
    destImage,
    escapeHtml,
    filterEligibleReturnTrips,
    filterPairableOutboundTrips,
    formatDateTime,
    formatMoney,
    paginate,
} from '../format.js';
import { renderChatWidget } from '../chatbot.js';

renderNavbar('home');
renderChatWidget();
const flashBox = document.getElementById('flash');
renderFlash(flashBox);

const $ = (id) => document.getElementById(id);
const form = $('tripSearchForm');
const oneway = $('tripTypeOneway');
const roundtrip = $('tripTypeRoundtrip');
let ratings = {};
const TRIPS_PAGE_SIZE = 6;
let allTrips = [];
let currentTripsPage = 1;
let outboundTripRef = null;
let outboundArrivalMinDate = '';

const TRIP_FIELDS = `id departureTime arrivalTime price availableSeats
    bus { busName licensePlate seatCount } route { id departure destination }`;
const SEARCH = `query($dep: String, $dest: String, $date: String, $busType: String, $timeSlot: String, $sort: String) {
    searchTrips(departure: $dep, destination: $dest, departureDate: $date, busType: $busType, timeSlot: $timeSlot, sortBy: $sort) { ${TRIP_FIELDS} }
}`;

// ===== Khôi phục bộ lọc từ URL (để có thể chia sẻ / tải lại trang) =====
const params = new URLSearchParams(window.location.search);
// Vé khứ hồi: có mặt khi khách đã chọn ghế chiều đi (id chuyến đi đó) và giờ đang ở bước chọn chuyến VỀ
const pickReturnForTripId = params.get('pickReturnFor');

$('departureInput').value = (pickReturnForTripId ? params.get('returnDep') : params.get('departure')) ?? '';
$('destinationInput').value = (pickReturnForTripId ? params.get('returnDest') : params.get('destination')) ?? '';
$('departureDateInput').value = (pickReturnForTripId ? params.get('returnDate') : params.get('departureDate')) ?? '';
$('returnDateInput').value = params.get('returnDate') ?? '';
$('sortBySelect').value = params.get('sortBy') ?? 'time_asc';
$('busTypeSelect').value = params.get('busType') ?? 'ALL';
$('timeSlotSelect').value = params.get('timeSlot') ?? 'ALL';
roundtrip.checked = !pickReturnForTripId && params.get('tripType') === 'ROUNDTRIP';
oneway.checked = !roundtrip.checked;

function isRoundTrip() {
    return roundtrip.checked;
}

function todayVn() {
    return new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' });
}

function syncReturnDateConstraints() {
    const today = todayVn();
    const minDep = outboundArrivalMinDate || today;
    $('departureDateInput').min = minDep;
    const depDate = $('departureDateInput').value;
    $('returnDateInput').min = depDate && depDate > today ? depDate : today;
}

function toggleTripType() {
    const round = isRoundTrip();
    $('returnDateWrap').classList.toggle('d-none', !round);
    $('returnDateInput').required = round;
    syncReturnDateConstraints();
    refreshOutboundLinks();
}

function validateRoundTripDates(tripDepartureDate = null) {
    if (pickReturnForTripId || !isRoundTrip()) return true;
    const returnDate = $('returnDateInput').value;
    if (!returnDate) {
        showAlert(flashBox, 'warning', 'Vui lòng chọn Ngày về khi đặt vé khứ hồi!');
        $('returnDateInput').focus();
        return false;
    }
    const depDate = $('departureDateInput').value;
    if (depDate && returnDate < depDate) {
        showAlert(flashBox, 'warning', 'Ngày về phải lớn hơn hoặc bằng ngày đi!');
        $('returnDateInput').focus();
        return false;
    }
    if (tripDepartureDate && returnDate < tripDepartureDate) {
        showAlert(flashBox, 'warning', 'Ngày về phải lớn hơn hoặc bằng ngày khởi hành của chuyến đi!');
        $('returnDateInput').focus();
        return false;
    }
    return true;
}

function filters() {
    return {
        dep: $('departureInput').value.trim() || null,
        dest: $('destinationInput').value.trim() || null,
        date: $('departureDateInput').value || null,
        busType: $('busTypeSelect').value,
        timeSlot: $('timeSlotSelect').value,
        sort: $('sortBySelect').value,
    };
}

function syncUrl(f) {
    if (pickReturnForTripId) {
        const query = new URLSearchParams({ pickReturnFor: pickReturnForTripId });
        if (f.dep) query.set('returnDep', f.dep);
        if (f.dest) query.set('returnDest', f.dest);
        if (f.date) query.set('returnDate', f.date);
        if (f.busType !== 'ALL') query.set('busType', f.busType);
        if (f.timeSlot !== 'ALL') query.set('timeSlot', f.timeSlot);
        if (f.sort !== 'time_asc') query.set('sortBy', f.sort);
        history.replaceState(null, '', `?${query.toString()}`);
        return;
    }
    const query = new URLSearchParams();
    if (f.dep) query.set('departure', f.dep);
    if (f.dest) query.set('destination', f.dest);
    if (f.date) query.set('departureDate', f.date);
    if (f.busType !== 'ALL') query.set('busType', f.busType);
    if (f.timeSlot !== 'ALL') query.set('timeSlot', f.timeSlot);
    if (f.sort !== 'time_asc') query.set('sortBy', f.sort);
    if (isRoundTrip()) {
        query.set('tripType', 'ROUNDTRIP');
        if ($('returnDateInput').value) query.set('returnDate', $('returnDateInput').value);
    }
    const qs = query.toString();
    history.replaceState(null, '', qs ? `?${qs}` : window.location.pathname);
}

function ratingHtml(routeId) {
    const r = ratings[routeId];
    if (!r || !r.count) return '';
    return `<div class="small mb-2"><span class="text-accent"><i class="bi bi-star-fill"></i></span>
        <span class="fw-semibold">${r.average.toFixed(1)}</span> <span class="text-muted">(${r.count} đánh giá)</span></div>`;
}

// Bước chọn chuyến VỀ: đi thẳng sang chọn ghế, mang theo id chuyến đi đã chọn ghế trước đó
// Tìm chuyến bình thường (khứ hồi): mang theo tiêu chí tìm chuyến về (đảo chiều đi/đến) để hỏi lại sau khi chọn ghế chiều đi
// Một chiều: giữ nguyên như cũ
function bookingHref(tripId, tripObj = null) {
    if (pickReturnForTripId) {
        return `seat-selection.html?tripId=${tripId}&outboundTripId=${pickReturnForTripId}`;
    }
    const trip = tripObj ?? allTrips.find((t) => String(t.id) === String(tripId));
    if (isRoundTrip() && $('returnDateInput').value) {
        const f = filters();
        const query = new URLSearchParams({
            tripId,
            roundTrip: '1',
            returnDep: trip?.route?.destination ?? f.dest ?? '',
            returnDest: trip?.route?.departure ?? f.dep ?? '',
            returnDate: $('returnDateInput').value,
        });
        return `seat-selection.html?${query.toString()}`;
    }
    return `seat-selection.html?tripId=${tripId}`;
}

function tripCard(trip) {
    const busName = trip.bus?.busName ?? 'Xe khách';
    const avail = trip.availableSeats ?? 0;
    const route = trip.route ? `${escapeHtml(trip.route.departure)} ➔ ${escapeHtml(trip.route.destination)}` : 'Tuyến đang cập nhật';
    return `
        <div class="col-md-6 col-lg-4">
            <div class="card trip-card border-0 shadow-sm rounded-4 h-100 overflow-hidden" data-trip-id="${trip.id}">
                <div class="trip-thumb-wrap">
                    <img src="${busImage(busName)}" alt="${escapeHtml(busName)}" onerror="this.style.display='none'">
                    <span class="badge badge-op text-white"><i class="bi bi-bus-front me-1"></i>${escapeHtml(busName)}</span>
                    <span class="badge badge-seats ${avail > 0 ? 'bg-success' : 'bg-danger'}">${avail > 0 ? `Còn ${avail} chỗ` : 'Hết vé'}</span>
                    <div class="route-overlay"><div class="fw-extrabold">${route}</div></div>
                </div>
                <div class="card-body p-4 d-flex flex-column">
                    ${trip.route ? ratingHtml(trip.route.id) : ''}
                    <div class="small text-muted mb-3">
                        <div class="mb-1"><i class="bi bi-clock text-success me-1"></i>Khởi hành: <strong class="text-dark">${formatDateTime(trip.departureTime)}</strong></div>
                        <div class="mb-1"><i class="bi bi-flag text-danger me-1"></i>Dự kiến đến: ${formatDateTime(trip.arrivalTime)}</div>
                        <div><i class="bi bi-upc-scan me-1"></i>Biển số: <span class="font-monospace">${escapeHtml(trip.bus?.licensePlate ?? '')}</span> · ${trip.bus?.seatCount ?? 40} chỗ</div>
                    </div>
                    <div class="mt-auto pt-3 border-top d-flex justify-content-between align-items-center">
                        <div><span class="text-muted small d-block">Giá vé</span><span class="fs-5 fw-bold text-danger">${formatMoney(trip.price)}</span></div>
                        <a href="${bookingHref(trip.id)}" class="btn btn-primary fw-bold px-3 btn-book-outbound" data-trip-id="${trip.id}">Chọn ghế & Đặt vé</a>
                    </div>
                </div>
            </div>
        </div>`;
}

function emptyState(message, showResetButton = true) {
    const resetBtn = showResetButton
        ? '<div><button type="button" class="btn btn-outline-primary btn-sm" id="btnShowAll">Xem tất cả chuyến xe</button></div>'
        : '';
    return `<div class="col-12"><div class="card border-0 shadow-sm rounded-4 p-5 text-center">
        <p class="text-muted mb-2">${message ?? 'Không tìm thấy chuyến xe nào phù hợp với điều kiện tìm kiếm.'}</p>
        ${resetBtn}
    </div></div>`;
}

function refreshOutboundLinks() {
    document.querySelectorAll('.btn-book-outbound').forEach((link) => {
        link.href = bookingHref(link.dataset.tripId);
    });
}

function renderTripsPagination(totalPages) {
    const box = $('tripsPagination');
    if (!allTrips.length || totalPages <= 1) {
        box.innerHTML = '';
        return;
    }
    const pageBtn = (page, label, disabled, active) => `
        <button type="button" class="btn btn-sm ${active ? 'btn-primary' : 'btn-outline-secondary'}" data-page="${page}" ${disabled ? 'disabled' : ''}>${label}</button>`;
    const buttons = [pageBtn(currentTripsPage - 1, 'Trang trước', currentTripsPage === 1, false)];
    for (let page = 1; page <= totalPages; page += 1) buttons.push(pageBtn(page, page, false, page === currentTripsPage));
    buttons.push(pageBtn(currentTripsPage + 1, 'Trang tiếp theo', currentTripsPage === totalPages, false));
    box.innerHTML = buttons.join('');
}

// Phân trang phía client: allTrips đã tải hết từ server, đổi trang chỉ cắt lại mảng, không gọi lại API
function renderTripsPage() {
    const { page, totalPages, pageItems } = paginate(allTrips, currentTripsPage, TRIPS_PAGE_SIZE);
    currentTripsPage = page;
    $('tripCountText').textContent = allTrips.length ? `Hiển thị ${pageItems.length} trên ${allTrips.length} chuyến` : '';
    $('tripsGrid').innerHTML = pageItems.length ? pageItems.map((t) => tripCard(t)).join('')
        : emptyState(pickReturnForTripId ? 'Không tìm thấy chuyến về phù hợp. Vui lòng đổi ngày hoặc điểm đến.' : null, !pickReturnForTripId);
    $('btnShowAll')?.addEventListener('click', resetSearch);
    renderTripsPagination(totalPages);
    refreshOutboundLinks();
}

$('tripsPagination').addEventListener('click', (event) => {
    const btn = event.target.closest('button[data-page]');
    if (!btn || btn.disabled) return;
    currentTripsPage = Number(btn.dataset.page);
    renderTripsPage();
    $('danh-sach-chuyen').scrollIntoView({ behavior: 'smooth' });
});

$('tripsGrid').addEventListener('click', (event) => {
    const link = event.target.closest('.btn-book-outbound');
    if (!link) return;
    const trip = allTrips.find((t) => String(t.id) === String(link.dataset.tripId));
    const tripDate = trip?.departureTime ? String(trip.departureTime).slice(0, 10) : null;
    if (!validateRoundTripDates(tripDate)) {
        event.preventDefault();
        return;
    }
    link.href = bookingHref(link.dataset.tripId, trip);
});

async function search() {
    const f = filters();
    syncUrl(f);
    $('outboundTitle').textContent = pickReturnForTripId
        ? 'Chuyến Về'
        : (isRoundTrip() && $('returnDateInput').value ? 'Chuyến Đi' : 'Các Chuyến Xe Đang Mở Bán');
    try {
        const data = await gql(SEARCH, f);
        let trips = data.searchTrips ?? [];

        if (pickReturnForTripId && outboundTripRef) {
            trips = filterEligibleReturnTrips(trips, outboundTripRef);
        }

        // Vé khứ hồi: chỉ hiện kết quả khi CẢ 2 chiều đều có chuyến hợp lệ (tách riêng bộ lọc giờ/loại xe cho chiều về)
        if (!pickReturnForTripId && isRoundTrip() && $('returnDateInput').value) {
            if (!trips.length) {
                allTrips = [];
                $('tripCountText').textContent = '';
                $('tripsGrid').innerHTML = emptyState('Không tìm thấy chuyến đi phù hợp với điều kiện tìm kiếm.');
                $('btnShowAll')?.addEventListener('click', resetSearch);
                $('tripsPagination').innerHTML = '';
                return;
            }
            const back = await gql(SEARCH, buildReturnPrecheckVars(f, $('returnDateInput').value));
            const returnTrips = back.searchTrips ?? [];
            if (!returnTrips.length) {
                allTrips = [];
                $('tripCountText').textContent = '';
                $('tripsGrid').innerHTML = emptyState(
                    'Không tìm thấy chuyến về phù hợp vào ngày đã chọn. Vui lòng đổi ngày về hoặc điểm đến.', false);
                $('tripsPagination').innerHTML = '';
                return;
            }
            trips = filterPairableOutboundTrips(trips, returnTrips);
            if (!trips.length) {
                allTrips = [];
                $('tripCountText').textContent = '';
                $('tripsGrid').innerHTML = emptyState(
                    'Không có chuyến về nào khởi hành sau giờ đến dự kiến của chuyến đi trong ngày đã chọn. Vui lòng chọn ngày về muộn hơn.', false);
                $('tripsPagination').innerHTML = '';
                return;
            }
        }

        allTrips = trips;
        currentTripsPage = 1;
        renderTripsPage();
    } catch (error) {
        $('tripsGrid').innerHTML = '';
        $('tripsPagination').innerHTML = '';
        showAlert(flashBox, 'danger', error.message);
    }
}

function resetSearch() {
    if (pickReturnForTripId) {
        $('departureDateInput').value = params.get('returnDate') ?? outboundArrivalMinDate ?? '';
        $('sortBySelect').value = 'time_asc';
        $('busTypeSelect').value = 'ALL';
        $('timeSlotSelect').value = 'ALL';
        search();
        return;
    }
    form.reset();
    $('sortBySelect').value = 'time_asc';
    $('busTypeSelect').value = 'ALL';
    $('timeSlotSelect').value = 'ALL';
    oneway.checked = true;
    toggleTripType();
    search();
}

form.addEventListener('submit', (event) => {
    event.preventDefault();
    if (!validateRoundTripDates()) return;
    search();
});
['sortBySelect', 'busTypeSelect', 'timeSlotSelect'].forEach((id) => $(id).addEventListener('change', search));
$('departureDateInput').addEventListener('change', () => {
    syncReturnDateConstraints();
    refreshOutboundLinks();
    if (pickReturnForTripId) search();
});
$('returnDateInput').addEventListener('change', () => {
    refreshOutboundLinks();
    if (isRoundTrip() && validateRoundTripDates()) search();
});
$('btnResetSearch').addEventListener('click', resetSearch);
oneway.addEventListener('change', () => { toggleTripType(); search(); });
roundtrip.addEventListener('change', toggleTripType);

async function loadRoutesAndRatings() {
    try {
        const data = await gql('query { allRoutes { id departure destination distanceKm } routeRatings { routeId average count } }');
        ratings = Object.fromEntries((data.routeRatings ?? []).map((r) => [r.routeId, r]));
        const routes = data.allRoutes ?? [];
        $('popularSection').classList.toggle('d-none', routes.length === 0);
        $('routesGrid').innerHTML = routes.map((r) => `
            <div class="col-sm-6 col-lg-3">
                <div class="card dest-card border-0 shadow-sm rounded-4" data-dep="${escapeHtml(r.departure)}" data-dest="${escapeHtml(r.destination)}">
                    <img src="${destImage(r.destination)}" alt="${escapeHtml(r.destination)}" onerror="this.style.display='none'">
                    <div class="dest-overlay">
                        <span class="badge badge-km">${r.distanceKm} km</span>
                        <div class="route-label">${escapeHtml(r.departure)} ➔ ${escapeHtml(r.destination)}</div>
                    </div>
                </div>
            </div>`).join('');
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
    }
}

$('routesGrid').addEventListener('click', (event) => {
    const card = event.target.closest('.dest-card');
    if (!card) return;
    $('departureInput').value = card.dataset.dep;
    $('destinationInput').value = card.dataset.dest;
    $('departureDateInput').value = '';
    search();
    $('danh-sach-chuyen').scrollIntoView({ behavior: 'smooth' });
});

async function loadRolePanels() {
    const role = getUser()?.role;
    if (role === 'EMPLOYEE') $('employeePanel').classList.remove('d-none');
    if (role !== 'ADMIN') return;
    $('adminPanel').classList.remove('d-none');
    try {
        const data = await gql('query { allBuses { id } allRoutes { id } allTrips { id } }');
        $('statBuses').textContent = `${data.allBuses.length} xe`;
        $('statRoutes').textContent = `${data.allRoutes.length} tuyến`;
        $('statTrips').textContent = `${data.allTrips.length} chuyến`;
    } catch {
        // số liệu nhanh không quan trọng, bỏ qua nếu lỗi
    }
}

// Đang ở bước chọn chuyến VỀ cho vé khứ hồi: thu gọn hero-copy nhưng giữ lại thanh đổi ngày về + bộ lọc giờ/loại xe/sắp xếp
function setupPickReturnMode() {
    if (!pickReturnForTripId) return;
    document.querySelector('.hero-copy')?.classList.add('d-none');
    const heroSection = document.querySelector('.hero-section');
    if (heroSection) heroSection.style.padding = '20px 0';
    $('tripTypeToggleWrap').classList.add('d-none');
    $('returnDateWrap').classList.add('d-none');
    $('departureInput').readOnly = true;
    $('destinationInput').readOnly = true;
    const dateLabel = document.querySelector('label[for="departureDateInput"]');
    if (dateLabel) dateLabel.innerHTML = '<i class="bi bi-calendar3 text-danger me-1"></i>Ngày về';
    $('adminPanel').classList.add('d-none');
    $('employeePanel').classList.add('d-none');
    $('popularSection').classList.add('d-none');
    $('pickReturnBanner').classList.remove('d-none');
}

async function loadOutboundReference() {
    if (!pickReturnForTripId) return;
    try {
        const data = await gql(
            'query($id: ID!) { tripById(id: $id) { id departureTime arrivalTime route { departure destination } } }',
            { id: pickReturnForTripId },
        );
        outboundTripRef = data.tripById ?? null;
        if (!outboundTripRef) return;
        const minIso = outboundTripRef.arrivalTime ?? outboundTripRef.departureTime;
        if (minIso) outboundArrivalMinDate = String(minIso).slice(0, 10);
        if (!$('departureInput').value && outboundTripRef.route?.destination) {
            $('departureInput').value = outboundTripRef.route.destination;
        }
        if (!$('destinationInput').value && outboundTripRef.route?.departure) {
            $('destinationInput').value = outboundTripRef.route.departure;
        }
        const bannerText = $('pickReturnBanner')?.querySelector('div');
        if (bannerText && outboundTripRef.route) {
            bannerText.innerHTML = `<i class="bi bi-arrow-repeat me-2"></i>Chiều đi đã chọn: <strong>${escapeHtml(outboundTripRef.route.departure)} ➔ ${escapeHtml(outboundTripRef.route.destination)}</strong> (đến dự kiến <strong>${formatDateTime(minIso)}</strong>) — chọn chuyến <strong>chiều về</strong> bên dưới.`;
        }
        syncReturnDateConstraints();
    } catch {
        // nếu tạm lỗi mạng thì backend vẫn kiểm tra chặt ở bước đặt vé
    }
}

setupPickReturnMode();
toggleTripType();
if (pickReturnForTripId) {
    loadOutboundReference().then(search);
} else {
    loadRolePanels();
    // Nạp điểm đánh giá trước để thẻ chuyến hiện luôn số sao
    loadRoutesAndRatings().then(search);
}
