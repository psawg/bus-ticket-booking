import { API_URL } from './config.js';
import { getToken, getUser, clearSession, updateStoredUser, homeFor, loginUrlWithNext } from './auth.js';

export const NETWORK_ERROR = 'Không kết nối được máy chủ. Vui lòng thử lại sau!';

async function post(query, variables) {
    const headers = { 'Content-Type': 'application/json' };
    const token = getToken();
    if (token) {
        headers.Authorization = `Bearer ${token}`;
    }
    try {
        const response = await fetch(`${API_URL}/graphql`, {
            method: 'POST',
            headers,
            body: JSON.stringify({ query, variables }),
        });
        return await response.json();
    } catch {
        throw new Error(NETWORK_ERROR);
    }
}

function redirect(url) {
    if (typeof window !== 'undefined') {
        window.location.href = url;
    }
}

// Lỗi kèm cờ redirecting: trang đang được chuyển đi, catch của trang không nên chuyển hướng/hiện lỗi đè lên
function redirectingError(message) {
    const error = new Error(message);
    error.redirecting = true;
    return error;
}

// Bị từ chối quyền: hỏi lại server vai trò hiện tại, vì admin có thể đã đổi vai trò khi người dùng đang đăng nhập
async function handleForbidden(message) {
    const stored = getUser();
    let me;
    try {
        me = (await post('query { me { id username fullName phone email role } }', {})).data?.me;
    } catch {
        return new Error(message);
    }
    if (!me) {
        clearSession();
        redirect(loginUrlWithNext());
        return redirectingError(message);
    }
    if (stored && me.role !== stored.role) {
        updateStoredUser({ ...stored, ...me });
        redirect(homeFor(me.role));
        return redirectingError(message);
    }
    return new Error(message);
}

// Gọi GraphQL backend: trả về `data`, ném Error với đúng thông báo nghiệp vụ nếu có lỗi
export async function gql(query, variables = {}) {
    const json = await post(query, variables);

    if (json.errors?.length) {
        const error = json.errors[0];
        const classification = error.extensions?.classification;
        if (classification === 'UNAUTHORIZED') {
            // Token hết hạn / tài khoản bị khóa: xóa phiên và đưa về trang đăng nhập
            clearSession();
            redirect(loginUrlWithNext());
            throw redirectingError(error.message);
        }
        if (classification === 'FORBIDDEN' && getToken()) {
            throw await handleForbidden(error.message);
        }
        throw new Error(error.message);
    }
    return json.data;
}
