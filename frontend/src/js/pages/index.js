import { gql } from '../api.js';
import { getUser } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, showAlert } from '../flash.js';
import { busImage, destImage, escapeHtml, formatDateTime, formatMoney } from '../format.js';

renderNavbar('home');
const flashBox = document.getElementById('flash');
renderFlash(flashBox);

const $ = (id) => document.getElementById(id);
const form = $('tripSearchForm');
const oneway = $('tripTypeOneway');
const roundtrip = $('tripTypeRoundtrip');
let ratings = {};
let selectedReturnTripId = null;

const TRIP_FIELDS = `id departureTime arrivalTime price availableSeats
    bus { busName licensePlate seatCount } route { id departure destination }`;
const SEARCH = `query($dep: String, $dest: String, $date: String, $busType: String, $timeSlot: String, $sort: String) {
    searchTrips(departure: $dep, destination: $dest, departureDate: $date, busType: $busType, timeSlot: $timeSlot, sortBy: $sort) { ${TRIP_FIELDS} }
}`;

// ===== Khôi phục bộ lọc từ URL (để có thể chia sẻ / tải lại trang) =====
const params = new URLSearchParams(window.location.search);
$('departureInput').value = params.get('departure') ?? '';
$('destinationInput').value = params.get('destination') ?? '';
$('departureDateInput').value = params.get('departureDate') ?? '';
$('returnDateInput').value = params.get('returnDate') ?? '';
$('sortBySelect').value = params.get('sortBy') ?? 'time_asc';
$('busTypeSelect').value = params.get('busType') ?? 'ALL';
$('timeSlotSelect').value = params.get('timeSlot') ?? 'ALL';
roundtrip.checked = params.get('tripType') === 'ROUNDTRIP';
oneway.checked = !roundtrip.checked;

function isRoundTrip() {
    return roundtrip.checked;
}

function toggleTripType() {
    $('returnDateWrap').classList.toggle('d-none', !isRoundTrip());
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

function bookingHref(tripId) {
    return selectedReturnTripId
        ? `seat-selection.html?tripId=${tripId}&returnTripId=${selectedReturnTripId}`
        : `seat-selection.html?tripId=${tripId}`;
}

function tripCard(trip, isReturn) {
    const busName = trip.bus?.busName ?? 'Xe khách';
    const avail = trip.availableSeats ?? 0;
    const route = trip.route ? `${escapeHtml(trip.route.departure)} ➔ ${escapeHtml(trip.route.destination)}` : 'Tuyến đang cập nhật';
    const action = isReturn
        ? `<button type="button" class="btn btn-outline-danger fw-bold px-3 btn-select-return" data-trip-id="${trip.id}">Chọn chuyến về này</button>`
        : `<a href="${bookingHref(trip.id)}" class="btn btn-primary fw-bold px-3 btn-book-outbound" data-trip-id="${trip.id}">Chọn ghế & Đặt vé</a>`;
    return `
        <div class="col-md-6 col-lg-4">
            <div class="card trip-card border-0 shadow-sm rounded-4 h-100 overflow-hidden ${isReturn ? 'return-trip-card' : ''}" data-trip-id="${trip.id}">
                <div class="trip-thumb-wrap">
                    <img src="${busImage(busName)}" alt="${escapeHtml(busName)}" onerror="this.style.display='none'">
                    <span class="badge bg-dark bg-opacity-75 position-absolute top-0 start-0 m-2 px-2 py-1"><i class="bi bi-bus-front me-1"></i>${escapeHtml(busName)}</span>
                    <span class="badge position-absolute top-0 end-0 m-2 ${avail > 0 ? 'bg-success' : 'bg-danger'}"><i class="bi bi-person-check me-1"></i>${avail > 0 ? `Còn ${avail} ghế` : 'Hết vé'}</span>
                </div>
                <div class="card-body p-4 d-flex flex-column">
                    <h3 class="fs-5 fw-bold text-dark mb-2">${route}</h3>
                    ${trip.route ? ratingHtml(trip.route.id) : ''}
                    <div class="small text-muted mb-3">
                        <div class="mb-1"><i class="bi bi-clock text-success me-1"></i>Khởi hành: <strong class="text-dark">${formatDateTime(trip.departureTime)}</strong></div>
                        <div class="mb-1"><i class="bi bi-flag text-danger me-1"></i>Dự kiến đến: ${formatDateTime(trip.arrivalTime)}</div>
                        <div><i class="bi bi-upc-scan me-1"></i>Biển số: <span class="font-monospace">${escapeHtml(trip.bus?.licensePlate ?? '')}</span> · ${trip.bus?.seatCount ?? 40} chỗ</div>
                    </div>
                    <div class="mt-auto pt-3 border-top d-flex justify-content-between align-items-center">
                        <div><span class="text-muted small d-block">Giá vé</span><span class="fs-5 fw-bold text-danger">${formatMoney(trip.price)}</span></div>
                        ${action}
                    </div>
                </div>
            </div>
        </div>`;
}

function emptyState() {
    return `<div class="col-12"><div class="card border-0 shadow-sm rounded-4 p-5 text-center">
        <p class="text-muted mb-2">Không tìm thấy chuyến xe nào phù hợp với điều kiện tìm kiếm.</p>
        <div><button type="button" class="btn btn-outline-primary btn-sm" id="btnShowAll">Xem tất cả chuyến xe</button></div>
    </div></div>`;
}

function refreshOutboundLinks() {
    document.querySelectorAll('.btn-book-outbound').forEach((link) => {
        link.href = bookingHref(link.dataset.tripId);
    });
}

async function search() {
    const f = filters();
    syncUrl(f);
    $('outboundTitle').textContent = isRoundTrip() ? 'Chuyến Đi' : 'Các Chuyến Xe Đang Mở Bán';
    try {
        const data = await gql(SEARCH, f);
        const trips = data.searchTrips ?? [];
        $('tripCountText').textContent = `Tìm thấy ${trips.length} chuyến phù hợp`;
        $('tripsGrid').innerHTML = trips.length ? trips.map((t) => tripCard(t, false)).join('') : emptyState();
        $('btnShowAll')?.addEventListener('click', resetSearch);

        const returnDate = $('returnDateInput').value;
        if (isRoundTrip() && returnDate) {
            // Chuyến về: đảo chiều điểm đi/đến, lọc theo ngày về
            const back = await gql(SEARCH, { ...f, dep: f.dest, dest: f.dep, date: returnDate });
            const returnTrips = back.searchTrips ?? [];
            $('returnSection').classList.remove('d-none');
            $('returnGrid').innerHTML = returnTrips.length
                ? returnTrips.map((t) => tripCard(t, true)).join('')
                : '<div class="col-12 text-muted">Không có chuyến về phù hợp với ngày đã chọn.</div>';
        } else {
            $('returnSection').classList.add('d-none');
            selectedReturnTripId = null;
        }
        refreshOutboundLinks();
    } catch (error) {
        $('tripsGrid').innerHTML = '';
        showAlert(flashBox, 'danger', error.message);
    }
}

function resetSearch() {
    form.reset();
    $('sortBySelect').value = 'time_asc';
    $('busTypeSelect').value = 'ALL';
    $('timeSlotSelect').value = 'ALL';
    oneway.checked = true;
    toggleTripType();
    search();
}

$('returnGrid').addEventListener('click', (event) => {
    const button = event.target.closest('.btn-select-return');
    if (!button) return;
    const tripId = button.dataset.tripId;
    selectedReturnTripId = selectedReturnTripId === tripId ? null : tripId;
    document.querySelectorAll('.return-trip-card').forEach((card) => card.classList.remove('border', 'border-danger', 'border-3'));
    document.querySelectorAll('.btn-select-return').forEach((b) => {
        const selected = b.dataset.tripId === selectedReturnTripId;
        b.classList.toggle('btn-danger', selected);
        b.classList.toggle('btn-outline-danger', !selected);
        b.textContent = selected ? 'Đã chọn ✓' : 'Chọn chuyến về này';
        if (selected) b.closest('.return-trip-card').classList.add('border', 'border-danger', 'border-3');
    });
    refreshOutboundLinks();
});

form.addEventListener('submit', (event) => {
    event.preventDefault();
    search();
});
['sortBySelect', 'busTypeSelect', 'timeSlotSelect'].forEach((id) => $(id).addEventListener('change', search));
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
                        <span class="badge bg-primary align-self-start mb-1">${r.distanceKm} km</span>
                        <div class="fw-bold fs-6">${escapeHtml(r.departure)} ➔ ${escapeHtml(r.destination)}</div>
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

toggleTripType();
loadRolePanels();
// Nạp điểm đánh giá trước để thẻ chuyến hiện luôn số sao
loadRoutesAndRatings().then(search);
