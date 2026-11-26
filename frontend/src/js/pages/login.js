import { gql } from '../api.js';
import { setSession, homeFor, googleLoginUrl, isLoggedIn, getUser } from '../auth.js';
import { renderFlash, showAlert } from '../flash.js';

const flashBox = document.getElementById('flash');
const params = new URLSearchParams(window.location.search);
const next = params.get('next');

document.getElementById('btnGoogle').href = googleLoginUrl();

if (params.get('registered')) showAlert(flashBox, 'success', 'Đăng ký thành công! Vui lòng đăng nhập.');
if (params.get('logout')) showAlert(flashBox, 'info', 'Bạn đã đăng xuất khỏi hệ thống.');
if (next) showAlert(flashBox, 'warning', 'Vui lòng đăng nhập để tiếp tục truy cập.');

// Lỗi từ luồng đăng nhập Google trả về qua #error=...
const hashError = new URLSearchParams(window.location.hash.slice(1)).get('error');
if (hashError) showAlert(flashBox, 'danger', hashError);
renderFlash(flashBox);

if (isLoggedIn() && !next) {
    window.location.href = homeFor(getUser().role);
}

// Chỉ cho phép quay lại trang nội bộ (chặn chuyển hướng sang website lạ qua ?next=)
function safeNext(target) {
    return target && /^[a-z0-9-]+\.html(\?.*)?$/i.test(target) ? target : null;
}

document.getElementById('loginForm').addEventListener('submit', async (event) => {
    event.preventDefault();
    const button = document.getElementById('btnLogin');
    button.disabled = true;
    try {
        const data = await gql(`
            mutation($u: String!, $p: String!) {
                login(username: $u, password: $p) { token user { id username fullName role email phone } }
            }`, {
            u: document.getElementById('username').value.trim(),
            p: document.getElementById('password').value,
        });
        setSession(data.login.token, data.login.user);
        window.location.href = safeNext(next) || homeFor(data.login.user.role);
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
        button.disabled = false;
    }
});
