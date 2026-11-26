import { gql } from '../api.js';
import { setSession, getUser, homeFor, googleLoginUrl } from '../auth.js';
import { setFlash, showAlert } from '../flash.js';

const flashBox = document.getElementById('flash');
document.getElementById('btnGoogle').href = googleLoginUrl();

const value = (id) => document.getElementById(id).value.trim();

document.getElementById('registerForm').addEventListener('submit', async (event) => {
    event.preventDefault();
    const password = document.getElementById('password').value;
    if (password.length < 6) {
        showAlert(flashBox, 'danger', 'Mật khẩu phải có tối thiểu 6 ký tự!');
        return;
    }
    if (password !== document.getElementById('confirmPassword').value) {
        showAlert(flashBox, 'danger', 'Mật khẩu xác nhận không khớp!');
        return;
    }

    const button = document.getElementById('btnRegister');
    button.disabled = true;
    try {
        const data = await gql(`
            mutation($in: RegisterInput!) {
                register(input: $in) { token user { id username fullName role email phone } }
            }`, {
            in: { username: value('username'), password, fullName: value('fullName'), phone: value('phone'), email: value('email') },
        });
        setSession(data.register.token, data.register.user);
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
        button.disabled = false;
        return;
    }

    // Tài khoản đã tạo xong: lưu thêm giới tính/ngày sinh/địa chỉ; nếu lỗi thì vẫn vào hệ thống và báo ở trang sau
    if (value('gender') || value('dateOfBirth') || value('address')) {
        try {
            await gql(`mutation($in: ProfileInput!) { updateProfile(input: $in) { id } }`, {
                in: {
                    fullName: value('fullName'), phone: value('phone'), email: value('email'),
                    gender: value('gender'), dateOfBirth: value('dateOfBirth'), address: value('address'),
                },
            });
        } catch (error) {
            setFlash('warning', `Đăng ký thành công nhưng chưa lưu được thông tin bổ sung: ${error.message} Bạn có thể cập nhật lại ở trang Hồ sơ.`);
        }
    }
    window.location.href = homeFor(getUser()?.role);
});
