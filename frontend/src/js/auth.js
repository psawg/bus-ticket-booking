import { API_URL } from './config.js';

const TOKEN_KEY = 'sgu_token';
const USER_KEY = 'sgu_user';

export function getToken() {
    return localStorage.getItem(TOKEN_KEY);
}

export function getUser() {
    try {
        return JSON.parse(localStorage.getItem(USER_KEY));
    } catch {
        return null;
    }
}

export function setSession(token, user) {
    localStorage.setItem(TOKEN_KEY, token);
    localStorage.setItem(USER_KEY, JSON.stringify(user));
}

export function updateStoredUser(user) {
    localStorage.setItem(USER_KEY, JSON.stringify(user));
}

export function clearSession() {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
}

export function isLoggedIn() {
    return Boolean(getToken() && getUser());
}

export function homeFor(role) {
    return role === 'ADMIN' ? 'admin-dashboard.html' : 'index.html';
}

export function googleLoginUrl() {
    return `${API_URL}/oauth2/authorization/google`;
}

export function loginUrlWithNext() {
    const next = window.location.pathname.replace(/^\//, '') + window.location.search;
    return `login.html?next=${encodeURIComponent(next)}`;
}

// Chặn trang theo vai trò: chưa đăng nhập -> login, sai vai trò -> access-denied. Trả về user nếu hợp lệ.
export function requireRole(...roles) {
    const user = getUser();
    if (!isLoggedIn()) {
        window.location.href = loginUrlWithNext();
        return null;
    }
    if (roles.length && !roles.includes(user.role)) {
        window.location.href = 'access-denied.html';
        return null;
    }
    return user;
}
