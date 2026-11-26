import { test, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import { installStorage } from './helpers.js';
import { gql, NETWORK_ERROR } from '../src/js/api.js';
import { setSession, isLoggedIn, getUser } from '../src/js/auth.js';

function respondWith(body) {
    globalThis.fetch = async () => ({ json: async () => body });
}

// Trả lần lượt từng body cho mỗi lần gọi fetch
function respondSequence(...bodies) {
    let i = 0;
    globalThis.fetch = async () => {
        const body = bodies[Math.min(i, bodies.length - 1)];
        i += 1;
        return { json: async () => body };
    };
}

const FORBIDDEN = { errors: [{ message: 'Bạn không có quyền thực hiện thao tác này!', extensions: { classification: 'FORBIDDEN' } }] };

beforeEach(() => {
    installStorage();
    globalThis.window = { location: { href: 'employee-tickets.html', pathname: '/employee-tickets.html', search: '' } };
});

test('gql trả về data và gửi kèm JWT', async () => {
    setSession('abc', { role: 'CUSTOMER' });
    let sentHeaders;
    globalThis.fetch = async (url, options) => {
        sentHeaders = options.headers;
        return { json: async () => ({ data: { me: { username: 'khachhang' } } }) };
    };
    const data = await gql('query { me { username } }');
    assert.equal(data.me.username, 'khachhang');
    assert.equal(sentHeaders.Authorization, 'Bearer abc');
});

test('lỗi nghiệp vụ trả nguyên văn thông báo từ server', async () => {
    respondWith({ errors: [{ message: 'Ghế A01 đã có người đặt', extensions: { classification: 'BAD_REQUEST' } }] });
    await assert.rejects(gql('mutation { x }'), { message: 'Ghế A01 đã có người đặt' });
});

test('UNAUTHORIZED clears session', async () => {
    setSession('expired', { role: 'CUSTOMER' });
    respondWith({ errors: [{ message: 'Vui lòng đăng nhập để tiếp tục!', extensions: { classification: 'UNAUTHORIZED' } }] });
    await assert.rejects(gql('query { myTickets { id } }'));
    assert.equal(isLoggedIn(), false);
});

test('UNAUTHORIZED: lỗi được đánh dấu redirecting để trang không ghi đè chuyển hướng về login', async () => {
    setSession('expired', { role: 'CUSTOMER' });
    window.location.pathname = '/payment.html';
    window.location.search = '?ref=PAY-1';
    respondWith({ errors: [{ message: 'Vui lòng đăng nhập để tiếp tục!', extensions: { classification: 'UNAUTHORIZED' } }] });
    await assert.rejects(gql('query { paymentOrder(paymentRef: "PAY-1") { status } }'), (error) => error.redirecting === true);
    assert.equal(window.location.href, `login.html?next=${encodeURIComponent('payment.html?ref=PAY-1')}`);
});

test('FORBIDDEN do vai trò đã bị đổi: cập nhật user lưu trữ và chuyển về trang của vai trò mới', async () => {
    setSession('tok', { username: 'nv2', role: 'EMPLOYEE' });
    respondSequence(FORBIDDEN, { data: { me: { username: 'nv2', fullName: 'NV 2', role: 'CUSTOMER' } } });
    await assert.rejects(gql('query { searchTickets { id } }'), (error) => error.redirecting === true);
    assert.equal(getUser().role, 'CUSTOMER');
    assert.equal(window.location.href, 'index.html');
});

test('FORBIDDEN khi vai trò không đổi: giữ nguyên thông báo, không chuyển trang', async () => {
    setSession('tok', { username: 'khachhang', role: 'CUSTOMER' });
    respondSequence(FORBIDDEN, { data: { me: { username: 'khachhang', fullName: 'Khách', role: 'CUSTOMER' } } });
    await assert.rejects(gql('query { dashboard { totalRevenue } }'), (error) => error.message === 'Bạn không có quyền thực hiện thao tác này!' && !error.redirecting);
    assert.equal(window.location.href, 'employee-tickets.html');
    assert.equal(isLoggedIn(), true);
});

test('FORBIDDEN mà phiên đã mất hiệu lực (me = null): xóa phiên và về login', async () => {
    setSession('tok', { username: 'x', role: 'EMPLOYEE' });
    respondSequence(FORBIDDEN, { data: { me: null } });
    await assert.rejects(gql('query { searchTickets { id } }'), (error) => error.redirecting === true);
    assert.equal(isLoggedIn(), false);
    assert.match(window.location.href, /^login\.html\?next=/);
});

test('network failure throws friendly message', async () => {
    globalThis.fetch = async () => { throw new TypeError('Failed to fetch'); };
    await assert.rejects(gql('query { me { id } }'), { message: NETWORK_ERROR });
    assert.equal(NETWORK_ERROR, 'Không kết nối được máy chủ. Vui lòng thử lại sau!');
});
