export function formatMoney(value) {
    return `${Number(value ?? 0).toLocaleString('en-US')} đ`;
}

// "2026-11-28T20:00" -> "20:00 - 28/11/2026" (đọc thẳng chuỗi để không bị lệch múi giờ)
export function formatDateTime(iso) {
    if (!iso) return '';
    const m = String(iso).match(/^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/);
    return m ? `${m[4]}:${m[5]} - ${m[3]}/${m[2]}/${m[1]}` : String(iso);
}

export function escapeHtml(value) {
    if (value === null || value === undefined) return '';
    return String(value)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

function normalize(text) {
    return String(text ?? '')
        .trim()
        .toLowerCase()
        .replace(/đ/g, 'd')
        .normalize('NFD')
        .replace(/[̀-ͯ]/g, '');
}

// Cùng quy tắc nhận diện loại xe với backend (ImageHelper)
export function busTypeCode(busName) {
    const text = normalize(busName);
    if (text.includes('cabin') || text.includes('phong')) return 'CABIN';
    if (text.includes('limousine')) return 'LIMOUSINE';
    if (text.includes('ghe ngoi')) return 'SEATER';
    return 'SLEEPER';
}

const BUS_IMAGES = {
    CABIN: '/images/buses/cabin.jpg',
    LIMOUSINE: '/images/buses/limousine.jpg',
    SEATER: '/images/buses/seater.jpg',
    SLEEPER: '/images/buses/sleeper.jpg',
};

export function busImage(busName) {
    return BUS_IMAGES[busTypeCode(busName)];
}

export function busTypeLabel(code) {
    return { CABIN: 'Cabin (Phòng đôi)', LIMOUSINE: 'Limousine', SEATER: 'Ghế ngồi', SLEEPER: 'Giường nằm' }[code] ?? 'Khác';
}

const DESTINATIONS = [
    ['da lat', 'dalat'], ['nha trang', 'nhatrang'], ['sapa', 'sapa'], ['sa pa', 'sapa'], ['hue', 'hue'],
    ['can tho', 'cantho'], ['vung tau', 'vungtau'], ['phan thiet', 'phanthiet'], ['mui ne', 'phanthiet'],
    ['quy nhon', 'quynhon'],
];

export function destImage(destination) {
    const text = normalize(destination);
    const match = DESTINATIONS.find(([keyword]) => text.includes(keyword));
    return match ? `/images/destinations/${match[1]}.jpg` : '/images/banners/hero-banner.jpg';
}

// Badge trạng thái vé dùng chung cho Vé của tôi / Soát vé / Quản lý vé (Pastel Light Mode — WCAG AA)
export function ticketStatusBadge(ticket) {
    const { status, paymentStatus } = ticket;
    if (status === 'PENDING_PAYMENT') {
        return '<span class="badge status-badge status-badge-warning"><i class="bi bi-hourglass-split"></i>Chờ thanh toán</span>';
    }
    if (status === 'BOOKED') {
        return '<span class="badge status-badge status-badge-success"><i class="bi bi-ticket-perforated"></i>Chờ lên xe</span>';
    }
    if (status === 'CHECKED_IN') {
        return '<span class="badge status-badge status-badge-success"><i class="bi bi-check-circle-fill"></i>Đã lên xe</span>';
    }
    if (paymentStatus === 'REFUND_PENDING') {
        return '<span class="badge status-badge status-badge-warning"><i class="bi bi-hourglass-split"></i>Đã hủy — Chờ hoàn tiền</span>';
    }
    if (paymentStatus === 'REFUNDED') {
        return '<span class="badge status-badge status-badge-info"><i class="bi bi-check2-circle"></i>Đã hủy — Đã hoàn tiền</span>';
    }
    if (paymentStatus === 'PAID') {
        return '<span class="badge status-badge status-badge-danger"><i class="bi bi-slash-circle"></i>Đã hủy — Không hoàn tiền</span>';
    }
    if (paymentStatus === 'EXPIRED') {
        return '<span class="badge status-badge status-badge-danger"><i class="bi bi-clock-history"></i>Hết hạn / Chưa thanh toán</span>';
    }
    return '<span class="badge status-badge status-badge-danger"><i class="bi bi-x-circle"></i>Đã hủy</span>';
}

export function seatsLabel(seats) {
    if (!seats.length) return 'Chưa chọn ghế nào';
    return `${[...seats].sort().join(', ')} (${seats.length} ghế)`;
}

export function queryParam(name) {
    return new URLSearchParams(window.location.search).get(name);
}

// Phân trang phía client cho danh sách chuyến (đã tải hết từ server, không gọi lại API khi đổi trang)
export function paginate(items, page, pageSize) {
    const totalPages = Math.max(1, Math.ceil(items.length / pageSize));
    const safePage = Math.min(Math.max(1, page), totalPages);
    const start = (safePage - 1) * pageSize;
    return { page: safePage, totalPages, pageItems: items.slice(start, start + pageSize) };
}

export function toDateTimeLocalValue(isoString) {
    if (!isoString) return '';
    return String(isoString).replace(' ', 'T').slice(0, 16);
}

export function safeInternalLink(link) {
    if (!link || typeof link !== 'string') return null;
    const trimmed = link.trim();
    return /^[a-zA-Z0-9_-]+\.html([?#].*)?$/.test(trimmed) ? trimmed : null;
}

export function promotionToFormValues(p) {
    return {
        promotionId: p?.id != null ? String(p.id) : '',
        code: p?.code ?? '',
        name: p?.name ?? '',
        description: p?.description ?? '',
        discountType: p?.discountType ?? 'PERCENT',
        discountValue: p?.discountValue ?? '',
        minOrderAmount: p?.minOrderAmount ?? 0,
        maxDiscountAmount: p?.maxDiscountAmount ?? '',
        startsAt: toDateTimeLocalValue(p?.startsAt),
        endsAt: toDateTimeLocalValue(p?.endsAt),
        usageLimit: p?.usageLimit ?? '',
        active: Boolean(p?.active),
    };
}

// Tham số kiểm tra trước chiều về: không sao chép timeSlot/busType của chiều đi sang chiều về
export function buildReturnPrecheckVars(filters, returnDate) {
    return {
        dep: filters.dest,
        dest: filters.dep,
        date: returnDate,
        busType: 'ALL',
        timeSlot: 'ALL',
        sort: 'time_asc',
    };
}

function isReverseRoute(outRoute, retRoute) {
    if (!outRoute?.departure || !outRoute?.destination || !retRoute?.departure || !retRoute?.destination) {
        return false;
    }
    return outRoute.departure.trim().toLowerCase() === retRoute.destination.trim().toLowerCase()
        && outRoute.destination.trim().toLowerCase() === retRoute.departure.trim().toLowerCase();
}

// Chỉ giữ các chuyến về khởi hành sau giờ đến dự kiến của chuyến đi và đúng chiều ngược lại
export function filterEligibleReturnTrips(returnTrips, outboundTrip) {
    if (!outboundTrip) return returnTrips ?? [];
    const minTime = new Date(outboundTrip.arrivalTime ?? outboundTrip.departureTime).getTime();
    return (returnTrips ?? []).filter((ret) => {
        const retDep = new Date(ret.departureTime).getTime();
        const timeOk = Number.isNaN(minTime) || retDep > minTime;
        const routeOk = !outboundTrip.route || !ret.route || isReverseRoute(outboundTrip.route, ret.route);
        return timeOk && routeOk;
    });
}

// Chỉ giữ các chuyến đi có ít nhất 1 chuyến về hợp lệ trong ngày về đã chọn
export function filterPairableOutboundTrips(outboundTrips, returnTrips) {
    return (outboundTrips ?? []).filter((out) => filterEligibleReturnTrips(returnTrips, out).length > 0);
}
