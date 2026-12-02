import { getUser, clearSession } from './auth.js';
import { escapeHtml } from './format.js';
import { gql } from './api.js';

function navItem(href, label, key, activeKey) {
    const active = key === activeKey ? ' active' : '';
    return `<a class="nav-link${active}" href="${href}">${label}</a>`;
}

export function updateNotificationBadgeCount(unreadCount) {
    const badge = document.getElementById('notificationBadge');
    if (!badge) return;
    const count = Number(unreadCount) || 0;
    badge.textContent = count > 99 ? '99+' : String(count);
    badge.classList.toggle('d-none', count <= 0);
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
        const manageActive = ['buses', 'routes', 'trips', 'admin-users', 'admin-tickets', 'refunds', 'promotions'].includes(activeKey) ? ' active' : '';
        items.push(`
            <div class="dropdown d-inline-block">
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
            </div>`);
    }

    const bellActive = activeKey === 'notifications' ? ' border-primary text-primary' : ' text-secondary';
    const userBlock = user
        ? `<a href="notifications.html" class="btn btn-light border rounded-circle position-relative d-inline-flex align-items-center justify-content-center${bellActive}" style="width: 38px; height: 38px;" title="Thông báo">
               <i class="bi bi-bell-fill"></i>
               <span id="notificationBadge" class="position-absolute top-0 start-100 translate-middle badge rounded-pill bg-danger d-none">0</span>
           </a>
           <a href="profile.html" class="user-chip" title="Xem & cập nhật hồ sơ cá nhân">
               <span class="avatar"><i class="bi bi-person-fill"></i></span>
               <span class="name">${escapeHtml(user.fullName)}</span>
               <span class="role-pill">${escapeHtml(role)}</span>
           </a>
           <button type="button" id="btnLogout" class="btn btn-outline-secondary btn-sm btn-guest">Đăng xuất</button>`
        : `<a class="btn btn-outline-primary btn-sm btn-guest" href="register.html">Đăng ký</a>
           <a class="btn btn-primary btn-sm btn-guest" href="login.html">Đăng nhập</a>`;

    container.innerHTML = `
        <header class="app-header">
            <nav class="navbar navbar-expand-lg container-fluid px-3 px-lg-4">
                <div class="d-flex flex-wrap align-items-center justify-content-between w-100 py-2 py-lg-0" style="min-height: 80px;">
                    <a href="index.html" class="d-flex align-items-center gap-3 text-decoration-none flex-shrink-0">
                        <span class="logo-badge"><i class="bi bi-bus-front-fill"></i></span>
                        <span class="d-flex flex-column">
                            <span class="brand-title">SGU <span class="accent">BUS TICKET</span></span>
                            <span class="brand-tagline">Dịch vụ xe khách cao cấp</span>
                        </span>
                    </a>

                    <button class="navbar-toggler d-lg-none" type="button" data-bs-toggle="collapse" data-bs-target="#navbarNav">
                        <span class="navbar-toggler-icon"></span>
                    </button>

                    <div class="collapse navbar-collapse flex-grow-0" id="navbarNav">
                        <div class="d-flex flex-column flex-lg-row align-items-lg-center gap-3 py-3 py-lg-0">
                            <div class="nav-pills-wrap">${items.join('')}</div>
                            <div class="d-flex align-items-center gap-2 flex-wrap">${userBlock}</div>
                        </div>
                    </div>
                </div>
            </nav>
        </header>`;

    document.getElementById('btnLogout')?.addEventListener('click', () => {
        clearSession();
        window.location.href = 'login.html?logout=true';
    });

    if (user) {
        gql('query { notifications { unreadCount } }').then(({ notifications }) => {
            updateNotificationBadgeCount(notifications?.unreadCount ?? 0);
        }).catch(() => { /* giữ navbar hoạt động khi thông báo tạm thời lỗi */ });
    }
}
