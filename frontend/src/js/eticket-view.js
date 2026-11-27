import { escapeHtml, formatDateTime, formatMoney } from './format.js';

function statusText(tk) {
    if (tk?.status === 'CHECKED_IN') {
        return { label: 'Đã lên xe', badgeClass: 'bg-info-subtle text-info-emphasis border-info-subtle' };
    }
    return { label: 'Đã thanh toán · Chờ lên xe', badgeClass: 'bg-success-subtle text-success border-success-subtle' };
}

function renderSingleTicketCard(tk) {
    const trip = tk?.trip;
    const routeText = trip?.route
        ? `${escapeHtml(trip.route.departure)} ➔ ${escapeHtml(trip.route.destination)}`
        : 'Đang cập nhật tuyến đường';
    const departureText = formatDateTime(trip?.departureTime);
    const busText = trip?.bus
        ? `${escapeHtml(trip.bus.busName || 'Xe khách')} · ${escapeHtml(trip.bus.licensePlate || '—')}`
        : '—';
    const st = statusText(tk);
    const qrImg = tk?.qrCodeDataUrl
        ? `<img src="${escapeHtml(tk.qrCodeDataUrl)}" alt="Mã QR vé ${escapeHtml(tk.ticketCode)}" class="img-fluid rounded-3 border bg-white p-2 shadow-sm" style="width:190px;height:190px;object-fit:contain;">`
        : '<div class="border rounded-3 p-4 text-muted small bg-light">Không có mã QR</div>';

    return `
        <article class="eticket-card card border rounded-4 shadow-sm overflow-hidden mb-3">
            <div class="eticket-header bg-primary text-white px-4 py-3 d-flex flex-wrap justify-content-between align-items-center gap-2">
                <div>
                    <div class="small text-uppercase opacity-75 fw-semibold">SGU BUS TICKET</div>
                    <div class="fs-5 fw-bold">Vé Điện Tử Lên Xe</div>
                </div>
                <div class="text-end">
                    <div class="small opacity-75">Mã vé</div>
                    <div class="font-monospace fs-5 fw-bold">${escapeHtml(tk.ticketCode)}</div>
                </div>
            </div>
            <div class="card-body p-4">
                <div class="row g-4 align-items-center">
                    <div class="col-md-7">
                        <div class="mb-3">
                            <div class="small text-muted">Tuyến đường</div>
                            <div class="fs-5 fw-bold text-dark">${routeText}</div>
                            <div class="small text-primary fw-semibold mt-1"><i class="bi bi-clock me-1"></i>Khởi hành: ${escapeHtml(departureText)}</div>
                        </div>
                        <div class="row g-2 small">
                            <div class="col-6">
                                <div class="text-muted">Hành khách</div>
                                <div class="fw-semibold text-dark">${escapeHtml(tk.passengerName || '—')}</div>
                            </div>
                            <div class="col-6">
                                <div class="text-muted">Số điện thoại</div>
                                <div class="fw-semibold text-dark">${escapeHtml(tk.passengerPhone || '—')}</div>
                            </div>
                            <div class="col-6">
                                <div class="text-muted">Phương tiện</div>
                                <div class="fw-semibold text-dark">${busText}</div>
                            </div>
                            <div class="col-3">
                                <div class="text-muted">Số ghế</div>
                                <div><span class="badge bg-dark fs-6">${escapeHtml(tk.seatNumber || '—')}</span></div>
                            </div>
                            <div class="col-3">
                                <div class="text-muted">Giá vé</div>
                                <div class="fw-bold text-success">${formatMoney(tk.totalPrice)}</div>
                            </div>
                        </div>
                        <div class="mt-3 pt-2 border-top d-flex flex-wrap align-items-center justify-content-between gap-2">
                            <span class="badge border ${st.badgeClass}">${st.label}</span>
                            <span class="small text-muted">Xuất trình mã QR này khi lên xe</span>
                        </div>
                    </div>
                    <div class="col-md-5 text-center border-md-start">
                        ${qrImg}
                        <div class="font-monospace fw-bold text-primary mt-2">${escapeHtml(tk.ticketCode)}</div>
                        <div class="small text-muted">Quét mã QR để soát vé nhanh</div>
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
    <style>
        body { background: #fff; padding: 20px; color: #212529; }
        .eticket-card { page-break-inside: avoid; break-inside: avoid; border: 1px solid #ced4da !important; }
        .eticket-header { -webkit-print-color-adjust: exact; print-color-adjust: exact; }
        @media print {
            body { padding: 0; }
            .no-print { display: none !important; }
        }
    </style>
</head>
<body>
    <div class="no-print d-flex justify-content-between align-items-center mb-3 pb-2 border-bottom">
        <span class="fw-bold text-primary">Xem trước bản in vé điện tử (${list.length} vé)</span>
        <button type="button" class="btn btn-primary btn-sm fw-bold" onclick="window.print()">In ngay</button>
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
