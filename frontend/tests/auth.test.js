import { test, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import { installStorage } from './helpers.js';
import { setSession, getUser, getToken, clearSession, isLoggedIn, homeFor, googleLoginUrl } from '../src/js/auth.js';

beforeEach(() => installStorage());

test('setSession lưu token và user', () => {
    setSession('jwt-token', { id: 1, username: 'admin', role: 'ADMIN' });
    assert.equal(getToken(), 'jwt-token');
    assert.equal(getUser().role, 'ADMIN');
    assert.equal(isLoggedIn(), true);
});

test('clearSession đăng xuất', () => {
    setSession('jwt-token', { id: 1, role: 'CUSTOMER' });
    clearSession();
    assert.equal(isLoggedIn(), false);
    assert.equal(getUser(), null);
});

test('homeFor đưa admin về dashboard, còn lại về trang chủ', () => {
    assert.equal(homeFor('ADMIN'), 'admin-dashboard.html');
    assert.equal(homeFor('EMPLOYEE'), 'index.html');
    assert.equal(homeFor('CUSTOMER'), 'index.html');
});

test('googleLoginUrl trỏ tới backend', () => {
    assert.equal(googleLoginUrl(), 'http://localhost:8080/oauth2/authorization/google');
});
