import { escapeHtml, formatDateTime, formatMoney } from './format.js';

function statusText(tk) {
    if (tk?.status === 'CHECKED_IN') {
        return { label: 'Đã lên xe', badgeClass: 'status-badge status-badge-info' };
    }
    return { label: 'Đã thanh toán · Chờ lên xe', badgeClass: 'status-badge status-badge-success' };
}

function renderSingleTicketCard(tk) {
    const trip = tk?.trip;
    const departure = trip?.route?.departure ? escapeHtml(trip.route.departure) : '—';
    const destination = trip?.route?.destination ? escapeHtml(trip.route.destination) : '—';
    const routeText = trip?.route
        ? `${departure} <i class="bi bi-arrow-right mx-1 text-primary"></i> ${destination}`
        : 'Đang cập nhật tuyến đường';
    const departureText = formatDateTime(trip?.departureTime);
    const busName = trip?.bus?.busName ? escapeHtml(trip.bus.busName) : 'Xe khách';
    const plate = trip?.bus?.licensePlate ? escapeHtml(trip.bus.licensePlate) : '—';
    const st = statusText(tk);
    const qrImg = tk?.qrCodeDataUrl
        ? `<div class="eticket-qr-box">
               <img src="${escapeHtml(tk.qrCodeDataUrl)}" alt="Mã QR vé ${escapeHtml(tk.ticketCode)}" style="width:176px;height:176px;object-fit:contain;display:block;background:#ffffff;">
           </div>`
        : '<div class="eticket-qr-box text-muted small" style="width:190px;height:190px;">Không có mã QR</div>';

    return `
        <article class="eticket-card card mb-3">
            <div class="eticket-header px-4 py-3 d-flex flex-wrap justify-content-between align-items-center gap-2">
                <div class="d-flex align-items-center gap-2">
                    <span class="d-inline-flex align-items-center justify-content-center rounded-3 bg-white bg-opacity-25" style="width:36px;height:36px;">
                        <i class="bi bi-bus-front-fill"></i>
                    </span>
                    <div>
                        <div class="small text-uppercase fw-bold" style="letter-spacing:0.06em;opacity:0.85;font-size:0.68rem;">SGU BUS TICKET · BOARDING PASS</div>
                        <div class="fs-6 fw-bold">Vé Điện Tử Lên Xe</div>
                    </div>
                </div>
                <div class="text-end">
                    <div class="small" style="opacity:0.85;font-size:0.72rem;">Mã vé điện tử</div>
                    <div class="font-monospace fs-5 fw-bold tabular-nums">${escapeHtml(tk.ticketCode)}</div>
                </div>
            </div>
            <div class="card-body p-4 bg-white">
                <div class="row g-4 align-items-center">
                    <div class="col-md-7">
                        <div class="surface-subtle p-3 mb-3">
                            <div class="small text-muted fw-semibold mb-1">Hành trình</div>
                            <div class="fs-5 fw-bold text-dark">${routeText}</div>
                            <div class="small text-primary fw-bold mt-1 tabular-nums">
                                <i class="bi bi-clock-fill me-1"></i>Khởi hành: ${escapeHtml(departureText)}
                            </div>
                        </div>
                        <div class="row g-3 small">
                            <div class="col-6">
                                <div class="text-muted">Hành khách</div>
                                <div class="fw-bold text-dark">${escapeHtml(tk.passengerName || '—')}</div>
                            </div>
                            <div class="col-6">
                                <div class="text-muted">Số điện thoại</div>
                                <div class="fw-semibold text-dark tabular-nums">${escapeHtml(tk.passengerPhone || '—')}</div>
                            </div>
                            <div class="col-6">
                                <div class="text-muted">Phương tiện</div>
                                <div class="fw-semibold text-dark">${busName}</div>
                                <span class="plate-pill mt-1">${plate}</span>
                            </div>
                            <div class="col-3">
                                <div class="text-muted mb-1">Số ghế</div>
                                <div><span class="seat-pill fs-6">${escapeHtml(tk.seatNumber || '—')}</span></div>
                            </div>
                            <div class="col-3">
                                <div class="text-muted mb-1">Giá vé</div>
                                <div class="fw-bold text-primary tabular-nums">${formatMoney(tk.totalPrice)}</div>
                            </div>
                        </div>
                        <div class="mt-3 pt-3 border-top d-flex flex-wrap align-items-center justify-content-between gap-2">
                            <span class="badge ${st.badgeClass}">${st.label}</span>
                            <span class="small text-muted"><i class="bi bi-qr-code-scan me-1"></i>Xuất trình QR khi lên xe</span>
                        </div>
                    </div>
                    <div class="col-md-5 text-center eticket-divider ps-md-4">
                        ${qrImg}
                        <div class="font-monospace fw-bold text-primary mt-2 tabular-nums">${escapeHtml(tk.ticketCode)}</div>
                        <div class="small text-muted">Nền trắng chuẩn quét camera 100%</div>
                    </div>
                </div>
            </div>
        </article>`;
}

export function renderETicketCardsHtml(tickets) {
    const list = Array.isArray(tickets) ? tickets.filter(Boolean) : [];
    if (!list.length) {
        return '<div class="alert alert-warning mb-0">Không có vé điện tử nào để hiển thị.</div>';
    }
    return list.map(renderSingleTicketCard).join('');
}

export function printETickets(tickets) {
    const list = Array.isArray(tickets) ? tickets.filter(Boolean) : [];
    if (!list.length) return;

    const popup = window.open('', '_blank', 'width=860,height=900');
    if (!popup) {
        window.print();
        return;
    }

    const cardsHtml = renderETicketCardsHtml(list);
    popup.document.open();
    popup.document.write(`<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <title>In Vé Điện Tử - SGU Bus Ticket</title>
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.2/dist/css/bootstrap.min.css" rel="stylesheet">
    <link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/bootstrap-icons@1.11.1/font/bootstrap-icons.css">
    <link rel="stylesheet" href="/css/theme.css">
    <style>
        body { background: #ffffff !important; padding: 24px; color: #0f172a; }
        .eticket-card { page-break-inside: avoid; break-inside: avoid; border: 1.5px solid #cbd5e1 !important; box-shadow: none !important; }
        .eticket-header { -webkit-print-color-adjust: exact; print-color-adjust: exact; }
        .eticket-qr-box { background: #ffffff !important; padding: 14px !important; border: 1.5px solid #cbd5e1 !important; }
        @media print {
            body { padding: 0; }
            .no-print { display: none !important; }
        }
    </style>
</head>
<body>
    <div class="no-print d-flex justify-content-between align-items-center mb-3 pb-2 border-bottom">
        <span class="fw-bold text-primary">Xem trước bản in vé điện tử (${list.length} vé)</span>
        <button type="button" class="btn btn-primary btn-sm fw-bold" onclick="window.print()"><i class="bi bi-printer me-1"></i>In ngay</button>
    </div>
    ${cardsHtml}
    <script>
        window.addEventListener('load', () => {
            setTimeout(() => { window.focus(); window.print(); }, 250);
        });
    </script>
</body>
</html>`);
    popup.document.close();
}
