import { getUser, clearSession } from './auth.js';
import { escapeHtml } from './format.js';
import { gql } from './api.js';

function navItem(href, label, key, activeKey) {
    const active = key === activeKey ? ' active fw-bold' : '';
    return `<li class="nav-item"><a class="nav-link${active}" href="${href}">${label}</a></li>`;
}

// Thanh điều hướng theo vai trò (tương đương fragments/navbar.html cũ), vẽ vào <div id="navbar">
export function renderNavbar(activeKey) {
    const container = document.getElementById('navbar');
    if (!container) return;
    const user = getUser();
    const role = user?.role;
    const items = [navItem('index.html', 'Trang chủ', 'home', activeKey)];

    if (!user || role === 'CUSTOMER') {
        items.push(navItem('index.html#danh-sach-chuyen', 'Lịch trình & Đặt vé', 'trips-list', activeKey));
    }
    if (role === 'CUSTOMER') {
        items.push(navItem('my-tickets.html', 'Vé của tôi', 'my-tickets', activeKey));
    }
    if (role === 'EMPLOYEE') {
        items.push(navItem('employee-trips.html', 'Điều hành chuyến', 'employee-trips', activeKey));
        items.push(navItem('employee-pos.html', 'Bán vé tại quầy', 'employee-pos', activeKey));
        items.push(navItem('employee-tickets.html', 'Soát vé & Check-in', 'employee-tickets', activeKey));
        items.push(navItem('refunds.html', '<i class="bi bi-cash-coin me-1"></i>Duyệt hoàn tiền', 'refunds', activeKey));
    }
    if (role === 'ADMIN') {
        items.push(navItem('admin-dashboard.html', '<i class="bi bi-bar-chart-line me-1"></i>Thống kê', 'admin-dashboard', activeKey));
        const manageActive = ['buses', 'routes', 'trips', 'admin-users', 'admin-tickets', 'refunds', 'promotions'].includes(activeKey) ? ' active fw-bold' : '';
        items.push(`
            <li class="nav-item dropdown">
                <a class="nav-link dropdown-toggle${manageActive}" href="#" role="button" data-bs-toggle="dropdown">Quản lý hệ thống</a>
                <ul class="dropdown-menu shadow border-0">
                    <li><a class="dropdown-item" href="buses.html"><i class="bi bi-bus-front text-primary me-2"></i>Quản lý Xe</a></li>
                    <li><a class="dropdown-item" href="routes.html"><i class="bi bi-signpost-split text-success me-2"></i>Quản lý Tuyến</a></li>
                    <li><a class="dropdown-item" href="trips.html"><i class="bi bi-calendar2-check text-danger me-2"></i>Quản lý Chuyến</a></li>
                    <li><hr class="dropdown-divider"></li>
                    <li><a class="dropdown-item" href="admin-tickets.html"><i class="bi bi-ticket-detailed text-warning me-2"></i>Quản lý Vé đặt</a></li>
                    <li><a class="dropdown-item" href="refunds.html"><i class="bi bi-cash-coin text-success me-2"></i>Duyệt hoàn tiền</a></li>
                    <li><a class="dropdown-item" href="admin-users.html"><i class="bi bi-people text-info me-2"></i>Quản lý Người dùng & NV</a></li>
                    <li><a class="dropdown-item" href="promotions.html"><i class="bi bi-percent text-danger me-2"></i>Mã khuyến mãi</a></li>
                </ul>
            </li>`);
    }

    if (user) {
        items.push(`
            <li class="nav-item ms-lg-2">
                <a href="notifications.html" class="nav-link position-relative" title="Thông báo">
                    <i class="bi bi-bell-fill"></i><span class="d-lg-none ms-1">Thông báo</span>
                    <span id="notificationBadge" class="position-absolute top-0 start-100 translate-middle badge rounded-pill bg-danger d-none">0</span>
                </a>
            </li>
            <li class="nav-item ms-lg-3 d-flex align-items-center gap-2">
                <a href="profile.html" class="badge bg-warning text-dark py-2 px-2 text-decoration-none" title="Xem & cập nhật hồ sơ cá nhân">
                    <i class="bi bi-person-circle me-1"></i>${escapeHtml(user.fullName)} (${escapeHtml(role)})
                </a>
                <button type="button" id="btnLogout" class="btn btn-outline-light btn-sm fw-bold">Đăng xuất</button>
            </li>`);
    } else {
        items.push(`
            <li class="nav-item ms-lg-3 d-flex gap-2">
                <a class="btn btn-outline-light btn-sm fw-bold px-3" href="register.html">Đăng ký</a>
                <a class="btn btn-light btn-sm text-primary fw-bold px-3" href="login.html">Đăng nhập</a>
            </li>`);
    }

    container.innerHTML = `
        <nav class="navbar navbar-expand-lg navbar-dark bg-primary shadow-sm">
            <div class="container">
                <a class="navbar-brand fw-bold" href="index.html"><i class="bi bi-bus-front-fill me-2"></i>SGU BUS TICKET</a>
                <button class="navbar-toggler" type="button" data-bs-toggle="collapse" data-bs-target="#navbarNav">
                    <span class="navbar-toggler-icon"></span>
                </button>
                <div class="collapse navbar-collapse" id="navbarNav">
                    <ul class="navbar-nav ms-auto fw-semibold align-items-lg-center">${items.join('')}</ul>
                </div>
            </div>
        </nav>`;

    document.getElementById('btnLogout')?.addEventListener('click', () => {
        clearSession();
        window.location.href = 'login.html?logout=true';
    });

    if (user) {
        gql('query { notifications { unreadCount } }').then(({ notifications }) => {
            const badge = document.getElementById('notificationBadge');
            if (!badge) return;
            badge.textContent = notifications.unreadCount;
            badge.classList.toggle('d-none', !notifications.unreadCount);
        }).catch(() => { /* giữ navbar hoạt động khi thông báo tạm thời lỗi */ });
    }
}
