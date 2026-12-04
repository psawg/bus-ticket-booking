import { Html5Qrcode } from 'html5-qrcode';
import { gql } from '../api.js';
import { requireRole } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, showAlert } from '../flash.js';
import { escapeHtml, formatDateTime, formatMoney, ticketStatusBadge } from '../format.js';
import { classifyScanFeedback, parseQrTicketCode, shouldSkipDuplicateScan } from '../qr-checkin.js';
import { playErrorBeep, playSuccessBeep } from '../sound.js';

const user = requireRole('EMPLOYEE', 'ADMIN');
renderNavbar('employee-tickets');
const $ = (id) => document.getElementById(id);
const flashBox = $('flash');
renderFlash(flashBox);
const refundModal = new bootstrap.Modal($('refundConfirmModal'));

let pendingRefundId = null;
let ticketsById = new Map();

let html5QrCode = null;
let scannerRunning = false;
let scanBusy = false;
let lastScan = null;
let activeScannedTicket = null;

const FIELDS = 'id ticketCode status paymentStatus refundAmount checkedInBy refundBankName refundAccountNumber refundAccountHolder';
const QR_TICKET_FIELDS = `
    id ticketCode passengerName passengerPhone passengerEmail seatNumber totalPrice
    status paymentStatus checkedInBy
    trip { id departureTime route { departure destination } bus { busName licensePlate } }
`;

function actionCell(tk) {
    if (tk.status === 'BOOKED') {
        return `<div class="d-inline-flex gap-1">
            <button type="button" class="btn btn-sm btn-success fw-bold" data-action="checkin" data-id="${tk.id}"><i class="bi bi-check-lg me-1"></i>Check-in</button>
            <button type="button" class="btn btn-sm btn-outline-danger" data-action="cancel" data-id="${tk.id}">Hủy</button>
        </div>`;
    }
    if (tk.status === 'CHECKED_IN') {
        return `<span class="small text-success fw-semibold"><i class="bi bi-person-check-fill me-1"></i>${escapeHtml(tk.checkedInBy || 'Nhân viên')}</span>`;
    }
    if (tk.status === 'CANCELLED' && tk.paymentStatus === 'REFUND_PENDING') {
        return `<button type="button" class="btn btn-sm btn-warning fw-semibold text-nowrap" data-action="refund" data-id="${tk.id}" data-code="${escapeHtml(tk.ticketCode)}"><i class="bi bi-cash-coin me-1"></i>Hoàn tiền</button>`;
    }
    return '<span class="text-muted small">—</span>';
}

function row(tk) {
    const route = tk.trip?.route ? `${escapeHtml(tk.trip.route.departure)} ➔ ${escapeHtml(tk.trip.route.destination)}` : '';
    return `<tr id="ticket-row-${tk.id}">
        <td class="ps-4 font-monospace fw-bold text-primary">${escapeHtml(tk.ticketCode)}</td>
        <td><div class="fw-bold">${escapeHtml(tk.passengerName)}</div><div class="small text-muted">${escapeHtml(tk.passengerPhone)}</div></td>
        <td><div class="fw-semibold">${route}</div><div class="small text-muted">${formatDateTime(tk.trip?.departureTime)}</div></td>
        <td><span class="badge bg-dark">${escapeHtml(tk.seatNumber)}</span></td>
        <td class="fw-bold text-success">${formatMoney(tk.totalPrice)}</td>
        <td class="status-cell">${ticketStatusBadge(tk)}</td>
        <td class="text-end pe-4 action-cell">${actionCell(tk)}</td>
    </tr>`;
}

function updateRow(tk) {
    if (!tk?.id) return;
    const existing = ticketsById.get(String(tk.id));
    if (existing) {
        ticketsById.set(String(tk.id), { ...existing, ...tk });
    }
    const tr = $(`ticket-row-${tk.id}`);
    if (!tr) return;
    tr.querySelector('.status-cell').innerHTML = ticketStatusBadge(tk);
    tr.querySelector('.action-cell').innerHTML = actionCell(tk);
}

async function search() {
    try {
        const data = await gql(`query($kw: String, $status: String) { searchTickets(keyword: $kw, status: $status) {
            id ticketCode passengerName passengerPhone passengerEmail seatNumber totalPrice refundAmount status paymentStatus checkedInBy
            cancelReason refundBankName refundAccountNumber refundAccountHolder
            trip { id departureTime route { departure destination } }
        } }`, { kw: $('keywordInput').value.trim() || null, status: $('statusSelect').value });
        const tickets = data.searchTickets ?? [];
        ticketsById = new Map(tickets.map((t) => [String(t.id), t]));
        $('ticketCountBadge').textContent = `Tổng: ${tickets.length} vé`;
        $('ticketsTableBody').innerHTML = tickets.length ? tickets.map(row).join('')
            : '<tr><td colspan="7" class="text-center py-4 text-muted">Không tìm thấy vé nào phù hợp.</td></tr>';
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
    }
}

async function loadTripFilterOptions() {
    try {
        const data = await gql('query { allTrips { id departureTime route { departure destination } } }');
        const trips = [...(data.allTrips ?? [])].sort((a, b) => String(a.departureTime).localeCompare(String(b.departureTime)));
        const options = ['<option value="">Tất cả các chuyến</option>'].concat(
            trips.map((t) => `<option value="${t.id}">Chuyến #${t.id} | ${t.route ? `${escapeHtml(t.route.departure)} ➔ ${escapeHtml(t.route.destination)}` : ''} | ${formatDateTime(t.departureTime)}</option>`),
        );
        $('qrTripFilter').innerHTML = options.join('');
    } catch {
        // Không chặn trang soát vé nếu nạp danh sách lọc chuyến lỗi
    }
}

function playFeedbackSound(kind) {
    if (!$('qrSoundSwitch').checked) return;
    if (kind === 'success') playSuccessBeep();
    else playErrorBeep();
}

function renderScanResult(result) {
    const feedback = classifyScanFeedback(result);
    const tk = result?.ticket || null;
    activeScannedTicket = tk;

    const card = $('qrScanResultCard');
    card.className = `border border-2 rounded-4 p-4 text-start ${feedback.cardClass}`;

    let detailsHtml = '';
    if (tk) {
        const route = tk.trip?.route
            ? `${escapeHtml(tk.trip.route.departure)} ➔ ${escapeHtml(tk.trip.route.destination)}`
            : '—';
        const busInfo = tk.trip?.bus
            ? `${escapeHtml(tk.trip.bus.busName || '')} (${escapeHtml(tk.trip.bus.licensePlate || '—')})`
            : '—';
        detailsHtml = `
            <div class="bg-white rounded-3 border p-3 mt-3">
                <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 pb-2 mb-2 border-bottom">
                    <div>
                        <span class="small text-muted">Mã vé:</span>
                        <span class="font-monospace fw-bold fs-5 text-primary ms-1">${escapeHtml(tk.ticketCode)}</span>
                    </div>
                    <div>${ticketStatusBadge(tk)}</div>
                </div>
                <div class="row g-2 small">
                    <div class="col-sm-6">
                        <div class="text-muted">Hành khách</div>
                        <div class="fw-bold text-dark">${escapeHtml(tk.passengerName || '—')}</div>
                        <div class="text-muted">${escapeHtml(tk.passengerPhone || '—')}</div>
                    </div>
                    <div class="col-sm-6">
                        <div class="text-muted">Chuyến xe</div>
                        <div class="fw-semibold text-dark">${route}</div>
                        <div class="text-muted">${formatDateTime(tk.trip?.departureTime)}</div>
                    </div>
                    <div class="col-sm-4">
                        <div class="text-muted">Số ghế</div>
                        <div><span class="badge bg-dark fs-6">${escapeHtml(tk.seatNumber || '—')}</span></div>
                    </div>
                    <div class="col-sm-4">
                        <div class="text-muted">Xe & Biển số</div>
                        <div class="fw-semibold text-dark">${busInfo}</div>
                    </div>
                    <div class="col-sm-4">
                        <div class="text-muted">Giá vé</div>
                        <div class="fw-bold text-success">${formatMoney(tk.totalPrice)}</div>
                    </div>
                </div>
                ${tk.checkedInBy ? `<div class="small text-success fw-semibold mt-2 pt-2 border-top"><i class="bi bi-person-check-fill me-1"></i>Người check-in: ${escapeHtml(tk.checkedInBy)}</div>` : ''}
            </div>`;
    }

    const actions = [];
    if (feedback.canManualCheckIn && tk?.id) {
        actions.push(`<button type="button" class="btn btn-success btn-lg fw-bold flex-grow-1" id="btnQrConfirmCheckIn" data-ticket-id="${tk.id}">
            <i class="bi bi-check-circle-fill me-1"></i>Xác nhận lên xe
        </button>`);
    }
    if (tk?.id && tk.paymentStatus === 'PAID' && (tk.status === 'BOOKED' || tk.status === 'CHECKED_IN') && tk.passengerEmail) {
        actions.push(`<button type="button" class="btn btn-outline-primary fw-semibold" id="btnQrResendEmail" data-ticket-id="${tk.id}">
            <i class="bi bi-envelope-arrow-up me-1"></i>Gửi lại email vé
        </button>`);
    }

    const actionsHtml = actions.length
        ? `<div class="d-flex flex-wrap gap-2 mt-3">${actions.join('')}</div><div id="qrCardActionStatus" class="small mt-2"></div>`
        : '';

    card.innerHTML = `
        <div class="d-flex align-items-start justify-content-between gap-2">
            <div class="d-flex align-items-center gap-2">
                <i class="bi ${feedback.icon} fs-3"></i>
                <div>
                    <div class="fw-bold fs-6 text-dark">${escapeHtml(feedback.title)}</div>
                    <div class="small text-dark">${escapeHtml(feedback.description)}</div>
                </div>
            </div>
            <span class="badge ${feedback.badgeClass}">${escapeHtml(feedback.badgeText)}</span>
        </div>
        ${detailsHtml}
        ${actionsHtml}
    `;
}

function showCameraError(message) {
    const box = $('qrCameraError');
    if (!message) {
        box.classList.add('d-none');
        box.textContent = '';
        return;
    }
    box.innerHTML = `<i class="bi bi-camera-video-off me-1"></i>${escapeHtml(message)}`;
    box.classList.remove('d-none');
}

function updateToggleButton() {
    const btn = $('btnToggleQrScanner');
    if (scannerRunning) {
        btn.className = 'btn btn-danger fw-bold shadow-sm';
        btn.innerHTML = '<i class="bi bi-camera-video-off-fill me-1"></i>Đóng Camera';
    } else {
        btn.className = 'btn btn-warning fw-bold shadow-sm';
        btn.innerHTML = '<i class="bi bi-camera-fill me-1"></i>Mở Camera Quét QR';
    }
}

async function handleQrDecoded(decodedText) {
    const parsedCode = parseQrTicketCode(decodedText);
    if (!parsedCode) return;

    const now = Date.now();
    if (scanBusy || shouldSkipDuplicateScan(parsedCode, lastScan, now, 2500)) {
        return;
    }

    scanBusy = true;
    lastScan = { code: parsedCode, at: now };

    const expectedTripId = $('qrTripFilter').value || null;
    const autoCheckIn = $('autoCheckInSwitch').checked;

    try {
        const data = await gql(`mutation($qr: String!, $tripId: ID, $auto: Boolean) {
            scanAndCheckInQr(qrContent: $qr, expectedTripId: $tripId, autoCheckIn: $auto) {
                valid code message autoCheckedIn
                ticket { ${QR_TICKET_FIELDS} }
            }
        }`, { qr: decodedText, tripId: expectedTripId, auto: autoCheckIn });

        const result = data.scanAndCheckInQr;
        renderScanResult(result);
        const feedback = classifyScanFeedback(result);
        playFeedbackSound(feedback.sound);

        if (result?.autoCheckedIn && result.ticket) {
            updateRow(result.ticket);
            showAlert(flashBox, 'success', `Auto Check-in thành công vé ${result.ticket.ticketCode} (${result.ticket.passengerName}).`);
        }
    } catch (error) {
        playFeedbackSound('error');
        renderScanResult({
            valid: false,
            code: 'NOT_FOUND',
            message: error.message || 'Không thể tra cứu mã QR lúc này.',
            autoCheckedIn: false,
            ticket: null,
        });
    } finally {
        scanBusy = false;
    }
}

async function startCamera() {
    showCameraError('');
    $('qrScannerPanel').classList.remove('d-none');

    if (scannerRunning) return;
    if (!html5QrCode) {
        html5QrCode = new Html5Qrcode('qrReader');
    }

    const config = { fps: 10, qrbox: { width: 220, height: 220 }, aspectRatio: 1.0 };

    try {
        await html5QrCode.start({ facingMode: 'environment' }, config, handleQrDecoded, () => {});
        scannerRunning = true;
        updateToggleButton();
    } catch {
        // Fallback sang danh sách camera khả dụng (ví dụ webcam laptop không nhận constraint facingMode)
        try {
            const cameras = await Html5Qrcode.getCameras();
            if (!cameras || !cameras.length) {
                throw new Error('Không tìm thấy thiết bị camera nào trên máy này.');
            }
            await html5QrCode.start(cameras[0].id, config, handleQrDecoded, () => {});
            scannerRunning = true;
            updateToggleButton();
        } catch (err) {
            scannerRunning = false;
            updateToggleButton();
            const rawMsg = String(err?.message || err || '');
            const friendly = rawMsg.toLowerCase().includes('permission') || rawMsg.toLowerCase().includes('notallowed')
                ? 'Trình duyệt chưa được cấp quyền truy cập Camera. Vui lòng cấp quyền Camera hoặc sử dụng ô tra cứu mã vé thủ công bên dưới.'
                : 'Không thể khởi động Camera trên thiết bị này. Vui lòng kiểm tra kết nối camera hoặc dùng ô tra cứu mã vé thủ công bên dưới.';
            showCameraError(friendly);
        }
    }
}

async function stopCamera(hidePanel = true) {
    if (html5QrCode && scannerRunning) {
        try {
            await html5QrCode.stop();
        } catch {
            // Bỏ qua lỗi khi camera đã dừng sẵn
        }
        try {
            html5QrCode.clear();
        } catch {
            // Bỏ qua lỗi dọn DOM
        }
    }
    scannerRunning = false;
    updateToggleButton();
    if (hidePanel) {
        $('qrScannerPanel').classList.add('d-none');
    }
}

$('btnToggleQrScanner').addEventListener('click', () => {
    if (scannerRunning || !$('qrScannerPanel').classList.contains('d-none')) {
        stopCamera(true);
    } else {
        startCamera();
    }
});

$('btnCloseQrPanel').addEventListener('click', () => {
    stopCamera(true);
});

window.addEventListener('beforeunload', () => {
    if (html5QrCode && scannerRunning) {
        html5QrCode.stop().catch(() => {});
    }
});

$('qrScanResultCard').addEventListener('click', async (event) => {
    const confirmBtn = event.target.closest('#btnQrConfirmCheckIn');
    if (confirmBtn) {
        const ticketId = confirmBtn.dataset.ticketId;
        confirmBtn.disabled = true;
        try {
            const data = await gql(`mutation($id: ID!) { checkInTicket(ticketId: $id) { ${QR_TICKET_FIELDS} } }`, { id: ticketId });
            const checkedTicket = data.checkInTicket;
            updateRow(checkedTicket);
            renderScanResult({
                valid: true,
                code: 'CHECKED_IN_OK',
                message: `Đã xác nhận lên xe thành công cho vé ${checkedTicket.ticketCode}.`,
                autoCheckedIn: false,
                ticket: checkedTicket,
            });
            playFeedbackSound('success');
            showAlert(flashBox, 'success', `Đã check-in thành công vé ${checkedTicket.ticketCode} (Bởi: ${checkedTicket.checkedInBy}).`);
        } catch (error) {
            playFeedbackSound('error');
            const statusEl = $('qrCardActionStatus');
            if (statusEl) {
                statusEl.className = 'small mt-2 text-danger fw-semibold';
                statusEl.textContent = error.message;
            }
            confirmBtn.disabled = false;
        }
        return;
    }

    const resendBtn = event.target.closest('#btnQrResendEmail');
    if (resendBtn) {
        const ticketId = resendBtn.dataset.ticketId;
        const statusEl = $('qrCardActionStatus');
        resendBtn.disabled = true;
        try {
            await gql('mutation($id: ID!) { resendTicketEmail(ticketId: $id) }', { id: ticketId });
            if (statusEl) {
                statusEl.className = 'small mt-2 text-success fw-semibold';
                statusEl.textContent = 'Đã gửi lại email vé điện tử kèm mã QR cho hành khách.';
            }
        } catch (error) {
            if (statusEl) {
                statusEl.className = 'small mt-2 text-danger fw-semibold';
                statusEl.textContent = error.message;
            }
            resendBtn.disabled = false;
        }
    }
});

$('ticketsTableBody').addEventListener('click', async (event) => {
    const button = event.target.closest('button[data-action]');
    if (!button) return;
    const { action, id } = button.dataset;
    try {
        if (action === 'checkin') {
            button.disabled = true;
            const data = await gql(`mutation($id: ID!) { checkInTicket(ticketId: $id) { ${FIELDS} } }`, { id });
            updateRow(data.checkInTicket);
            showAlert(flashBox, 'success', `Đã check-in thành công vé ${data.checkInTicket.ticketCode} (Bởi: ${data.checkInTicket.checkedInBy}).`);
        } else if (action === 'cancel') {
            if (!confirm('Xác nhận hủy vé này? Chính sách tự động áp dụng: ≥ 24h hoàn 100%, 4–<24h hoàn 70%, dưới 4h hoàn 0đ (không chuyển chờ hoàn).')) return;
            button.disabled = true;
            const data = await gql(`mutation($id: ID!) { cancelTicket(ticketId: $id) { ${FIELDS} } }`, { id });
            updateRow(data.cancelTicket);
            const note = data.cancelTicket.paymentStatus === 'REFUND_PENDING'
                ? ` Số tiền chờ hoàn: ${formatMoney(data.cancelTicket.refundAmount)}.`
                : ' Không phát sinh hoàn tiền (0 đ).';
            showAlert(flashBox, 'warning', `Đã hủy vé ${data.cancelTicket.ticketCode} và mở lại ghế trống.${note}`);
        } else if (action === 'refund') {
            pendingRefundId = id;
            const tk = ticketsById.get(String(id));
            $('refundModalTicketCode').textContent = button.dataset.code;
            const bankHtml = (tk?.refundBankName || tk?.refundAccountNumber || tk?.refundAccountHolder)
                ? `<div class="mt-1"><strong>TK nhận hoàn:</strong> ${escapeHtml(tk.refundBankName || '—')} · <span class="font-monospace">${escapeHtml(tk.refundAccountNumber || '—')}</span> · ${escapeHtml(tk.refundAccountHolder || '—')}</div>`
                : '<div class="mt-1 text-muted fst-italic">Chưa có thông tin ngân hàng (hoàn trực tiếp tại quầy).</div>';
            $('refundModalDetails').innerHTML = `<div><strong>Số tiền cần hoàn:</strong> <span class="text-success fw-bold">${formatMoney(tk?.refundAmount ?? tk?.totalPrice ?? 0)}</span></div>${bankHtml}`;
            $('refundModalNote').value = '';
            refundModal.show();
        }
    } catch (error) {
        playFeedbackSound('error');
        showAlert(flashBox, 'danger', error.message);
        button.disabled = false;
        // Trạng thái vé có thể đã đổi (đã check-in/đã hủy bởi người khác) -> làm mới bảng để hiển thị đúng
        if (action === 'checkin') search();
    }
});

$('refundModalConfirmBtn').addEventListener('click', async () => {
    refundModal.hide();
    try {
        const note = $('refundModalNote').value.trim() || null;
        const data = await gql(`mutation($id: ID!, $note: String) { confirmRefund(ticketId: $id, refundNote: $note) { ${FIELDS} } }`, { id: pendingRefundId, note });
        updateRow(data.confirmRefund);
        showAlert(flashBox, 'success', `Đã xác nhận hoàn tiền cho vé ${data.confirmRefund.ticketCode}.`);
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
    }
});

$('ticketSearchForm').addEventListener('submit', (event) => { event.preventDefault(); search(); });
$('statusSelect').addEventListener('change', search);
$('btnResetTickets').addEventListener('click', () => { $('keywordInput').value = ''; $('statusSelect').value = 'ALL'; search(); });

if (user) {
    search();
    loadTripFilterOptions();
}
