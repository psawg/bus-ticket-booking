import { gql } from '../api.js';
import { clearSession, loginUrlWithNext, requireRole, updateStoredUser } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, showAlert } from '../flash.js';

const USER_FIELDS = 'id username fullName phone email role gender dateOfBirth address employeeCode cccd department workingStation';
const ROLE_BADGES = {
    ADMIN: '<span class="badge status-badge status-badge-danger px-3 py-2">QUẢN TRỊ VIÊN (ADMIN)</span>',
    EMPLOYEE: '<span class="badge status-badge status-badge-warning px-3 py-2">NHÂN VIÊN ĐIỀU HÀNH</span>',
    CUSTOMER: '<span class="badge status-badge status-badge-info px-3 py-2">KHÁCH HÀNG THÀNH VIÊN</span>',
};

const user = requireRole();
renderNavbar('profile');
const $ = (id) => document.getElementById(id);
const flashBox = $('flash');
renderFlash(flashBox);

function fill(me) {
    $('cardFullName').textContent = me.fullName ?? '';
    $('cardUsername').textContent = `@${me.username}`;
    $('cardRole').innerHTML = ROLE_BADGES[me.role] ?? '';
    for (const field of ['fullName', 'phone', 'email', 'gender', 'dateOfBirth', 'address']) {
        $(field).value = me[field] ?? '';
    }
    const isStaff = me.role === 'EMPLOYEE' || me.role === 'ADMIN';
    $('staffCard').classList.toggle('d-none', !isStaff);
    $('staffCode').textContent = me.employeeCode ?? 'Chưa cập nhật';
    $('staffCccd').textContent = me.cccd ?? 'Chưa cập nhật';
    $('staffDepartment').textContent = me.department ?? 'Chưa phân công';
    $('staffStation').textContent = me.workingStation ?? 'Chưa phân công';
    $('passwordForm').classList.toggle('d-none', Boolean(me.googleAccount));
    $('googlePasswordNote').classList.toggle('d-none', !me.googleAccount);
}

async function load() {
    const data = await gql(`query { me { ${USER_FIELDS} googleAccount } }`);
    if (!data.me) {
        // Token hết hạn / tài khoản bị khóa: `me` trả null thay vì lỗi -> về trang đăng nhập
        clearSession();
        window.location.href = loginUrlWithNext();
        return;
    }
    fill(data.me);
}

$('profileForm').addEventListener('submit', async (event) => {
    event.preventDefault();
    try {
        const input = Object.fromEntries(['fullName', 'phone', 'email', 'gender', 'dateOfBirth', 'address']
            .map((field) => [field, $(field).value.trim()]));
        const data = await gql(`mutation($in: ProfileInput!) { updateProfile(input: $in) { ${USER_FIELDS} } }`, { in: input });
        fill(data.updateProfile);
        updateStoredUser(data.updateProfile);
        renderNavbar('profile');
        showAlert(flashBox, 'success', 'Cập nhật thông tin hồ sơ thành công!');
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
    }
});

$('passwordForm').addEventListener('submit', async (event) => {
    event.preventDefault();
    const newPassword = $('newPassword').value;
    if (newPassword !== $('confirmPassword').value) {
        showAlert(flashBox, 'danger', 'Mật khẩu mới xác nhận không khớp!');
        return;
    }
    try {
        await gql('mutation($c: String!, $n: String!) { changePassword(currentPassword: $c, newPassword: $n) }', {
            c: $('currentPassword').value, n: newPassword,
        });
        event.target.reset();
        showAlert(flashBox, 'success', 'Đổi mật khẩu thành công!');
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
    }
});

if (user) {
    load().catch((error) => showAlert(flashBox, 'danger', error.message));
}
