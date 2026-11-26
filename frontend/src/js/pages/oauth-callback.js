import { gql } from '../api.js';
import { setSession, clearSession, homeFor } from '../auth.js';
import { setFlash } from '../flash.js';

// Backend chuyển về đây với #token=<JWT> sau khi Google xác thực thành công
const token = new URLSearchParams(window.location.hash.slice(1)).get('token');
history.replaceState(null, '', window.location.pathname); // xóa token khỏi thanh địa chỉ

async function finish() {
    if (!token) {
        setFlash('danger', 'Đăng nhập Google thất bại, vui lòng thử lại!');
        window.location.href = 'login.html';
        return;
    }
    setSession(token, {});
    try {
        const data = await gql('query { me { id username fullName role email phone } }');
        if (!data.me) throw new Error('Phiên đăng nhập Google không hợp lệ!');
        setSession(token, data.me);
        window.location.href = homeFor(data.me.role);
    } catch (error) {
        clearSession();
        setFlash('danger', error.message);
        window.location.href = 'login.html';
    }
}

finish();
