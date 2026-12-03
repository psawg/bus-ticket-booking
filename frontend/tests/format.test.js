import { test } from 'node:test';
import assert from 'node:assert/strict';
import { formatMoney, formatDateTime, busImage, destImage, escapeHtml } from '../src/js/format.js';

test('formatMoney dùng dấu phẩy ngăn cách hàng nghìn', () => {
    assert.equal(formatMoney(250000), '250,000 đ');
    assert.equal(formatMoney(null), '0 đ');
});

test('formatDateTime đổi ISO sang HH:mm - dd/MM/yyyy', () => {
    assert.equal(formatDateTime('2026-11-28T20:00'), '20:00 - 28/11/2026');
    assert.equal(formatDateTime('2026-11-28T20:00:00'), '20:00 - 28/11/2026');
    assert.equal(formatDateTime(null), '');
});

test('busImage nhận diện loại xe theo tên', () => {
    assert.equal(busImage('Sao Việt - Cabin Đôi Sapa'), '/images/buses/cabin.jpg');
    assert.equal(busImage('Kumho Samco - Ghế ngồi'), '/images/buses/seater.jpg');
    assert.equal(busImage('Thành Bưởi - Limousine'), '/images/buses/limousine.jpg');
    assert.equal(busImage('Phương Trang - Giường nằm'), '/images/buses/sleeper.jpg');
});

test('destImage nhận diện điểm đến', () => {
    assert.equal(destImage('Đà Lạt'), '/images/destinations/dalat.jpg');
    assert.equal(destImage('Nơi lạ'), '/images/banners/hero-banner.jpg');
});

test('escapeHtml chặn chèn HTML từ dữ liệu người dùng', () => {
    assert.equal(escapeHtml('<b>"A" & \'B\'</b>'), '&lt;b&gt;&quot;A&quot; &amp; &#39;B&#39;&lt;/b&gt;');
    assert.equal(escapeHtml(null), '');
});

import {
    ticketStatusBadge,
    seatsLabel,
    paginate,
    buildReturnPrecheckVars,
    filterEligibleReturnTrips,
    filterPairableOutboundTrips,
} from '../src/js/format.js';

test('paginate cắt đúng trang và gộp về trang cuối khi vượt quá', () => {
    const items = Array.from({ length: 27 }, (_, i) => i);
    const p1 = paginate(items, 1, 6);
    assert.equal(p1.totalPages, 5);
    assert.deepEqual(p1.pageItems, [0, 1, 2, 3, 4, 5]);

    const p5 = paginate(items, 5, 6);
    assert.deepEqual(p5.pageItems, [24, 25, 26]);

    const overflow = paginate(items, 99, 6);
    assert.equal(overflow.page, 5);

    const empty = paginate([], 1, 6);
    assert.equal(empty.totalPages, 1);
    assert.deepEqual(empty.pageItems, []);
});

test('ticketStatusBadge hiển thị đúng trạng thái hoàn tiền', () => {
    assert.match(ticketStatusBadge({ status: 'CANCELLED', paymentStatus: 'REFUND_PENDING' }), /Chờ hoàn tiền/);
    assert.match(ticketStatusBadge({ status: 'CANCELLED', paymentStatus: 'REFUNDED' }), /Đã hoàn tiền/);
    assert.match(ticketStatusBadge({ status: 'CANCELLED', paymentStatus: 'EXPIRED' }), /Hết hạn/);
    assert.match(ticketStatusBadge({ status: 'BOOKED', paymentStatus: 'PAID' }), /Chờ lên xe/);
    assert.match(ticketStatusBadge({ status: 'CHECKED_IN', paymentStatus: 'PAID' }), /Đã lên xe/);
    assert.match(ticketStatusBadge({ status: 'PENDING_PAYMENT', paymentStatus: 'PENDING' }), /Chờ thanh toán/);
});

test('seatsLabel sắp xếp ghế và đếm số lượng', () => {
    assert.equal(seatsLabel(['A02', 'A01']), 'A01, A02 (2 ghế)');
    assert.equal(seatsLabel([]), 'Chưa chọn ghế nào');
});

test('buildReturnPrecheckVars tách riêng bộ lọc busType và timeSlot cho chiều về', () => {
    const vars = buildReturnPrecheckVars(
        { dep: 'TP. Hồ Chí Minh', dest: 'Đà Lạt', date: '2026-12-05', busType: 'CABIN', timeSlot: 'EVENING', sort: 'price_asc' },
        '2026-12-07',
    );
    assert.deepEqual(vars, {
        dep: 'Đà Lạt',
        dest: 'TP. Hồ Chí Minh',
        date: '2026-12-07',
        busType: 'ALL',
        timeSlot: 'ALL',
        sort: 'time_asc',
    });
});

test('filterEligibleReturnTrips và filterPairableOutboundTrips chặn chuyến về trước giờ đến chiều đi hoặc sai tuyến', () => {
    const outMorning = {
        id: '1',
        departureTime: '2026-12-05T07:45:00',
        arrivalTime: '2026-12-05T10:15:00',
        route: { departure: 'Đà Nẵng', destination: 'Huế' },
    };
    const outLate = {
        id: '2',
        departureTime: '2026-12-05T18:00:00',
        arrivalTime: '2026-12-05T20:30:00',
        route: { departure: 'Đà Nẵng', destination: 'Huế' },
    };
    const returnCandidates = [
        { id: '10', departureTime: '2026-12-05T08:30:00', route: { departure: 'Huế', destination: 'Đà Nẵng' } },
        { id: '11', departureTime: '2026-12-05T18:30:00', route: { departure: 'Huế', destination: 'Đà Nẵng' } },
        { id: '12', departureTime: '2026-12-05T22:00:00', route: { departure: 'Sapa', destination: 'Hà Nội' } },
    ];

    const eligibleForMorning = filterEligibleReturnTrips(returnCandidates, outMorning);
    assert.deepEqual(eligibleForMorning.map((t) => t.id), ['11']);

    const pairable = filterPairableOutboundTrips([outMorning, outLate], returnCandidates);
    assert.deepEqual(pairable.map((t) => t.id), ['1']);
});
