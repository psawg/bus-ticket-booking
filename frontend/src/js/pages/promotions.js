import { gql } from '../api.js';
import { requireRole } from '../auth.js';
import { renderNavbar } from '../navbar.js';
import { renderFlash, showAlert } from '../flash.js';
import { escapeHtml, formatMoney, promotionToFormValues } from '../format.js';

const user = requireRole('ADMIN');
renderNavbar('promotions');
const $ = (id) => document.getElementById(id);
const flashBox = $('flash');
renderFlash(flashBox);
let promotions = [];

function renderRows() {
    $('promotionRows').innerHTML = promotions.length ? promotions.map((p) => `
        <tr>
            <td class="ps-4"><span class="badge status-badge status-badge-info font-monospace">${escapeHtml(p.code)}</span></td>
            <td>
                <div class="fw-bold text-dark">${escapeHtml(p.name)}${p.active
                    ? ' <span class="badge status-badge status-badge-success ms-1">Đang mở</span>'
                    : ' <span class="badge status-badge status-badge-neutral ms-1">Tạm tắt</span>'}</div>
                <small class="text-muted">${escapeHtml(p.description || '')}</small>
            </td>
            <td class="fw-bold text-primary tabular-nums">${p.discountType === 'PERCENT' ? `${p.discountValue}%` : formatMoney(p.discountValue)}${p.maxDiscountAmount ? `<small class="d-block text-muted fw-normal">tối đa ${formatMoney(p.maxDiscountAmount)}</small>` : ''}</td>
            <td class="small text-muted tabular-nums">${p.startsAt ? escapeHtml(String(p.startsAt).slice(0, 16).replace('T', ' ')) : 'Ngay'}<br>${p.endsAt ? escapeHtml(String(p.endsAt).slice(0, 16).replace('T', ' ')) : 'Không hạn'}</td>
            <td class="fw-semibold tabular-nums">${p.usedCount} / ${p.usageLimit ?? '∞'}</td>
            <td class="text-end pe-4">
                <button type="button" class="btn btn-sm btn-outline-primary edit me-1" data-id="${p.id}" title="Chỉnh sửa" aria-label="Chỉnh sửa"><i class="bi bi-pencil"></i></button>
                <button type="button" class="btn btn-sm btn-outline-danger delete" data-id="${p.id}" title="Xóa" aria-label="Xóa"><i class="bi bi-trash"></i></button>
            </td>
        </tr>`).join('') : '<tr><td colspan="6" class="text-center py-5 text-muted">Chưa có chương trình khuyến mãi nào.</td></tr>';
}

async function load() {
    const data = await gql(`query { promotions { id code name description discountType discountValue minOrderAmount maxDiscountAmount startsAt endsAt usageLimit usedCount active createdAt } }`);
    promotions = data.promotions ?? [];
    renderRows();
}

function reset() {
    $('promotionForm').reset();
    $('promotionId').value = '';
    $('active').checked = true;
}

$('promotionForm').addEventListener('submit', async (event) => {
    event.preventDefault();
    const saveBtn = event.currentTarget.querySelector('button[type="submit"]');
    if (saveBtn.disabled) return;
    saveBtn.disabled = true;
    try {
        const number = (id) => $(id).value === '' ? null : Number($(id).value);
        await gql(`mutation($in: PromotionInput!) { savePromotion(input: $in) { id } }`, {
            in: {
                id: $('promotionId').value || null,
                code: $('code').value.trim().toUpperCase(),
                name: $('name').value.trim(),
                description: $('description').value.trim() || null,
                discountType: $('discountType').value,
                discountValue: number('discountValue'),
                minOrderAmount: number('minOrderAmount') ?? 0,
                maxDiscountAmount: number('maxDiscountAmount'),
                startsAt: $('startsAt').value || null,
                endsAt: $('endsAt').value || null,
                usageLimit: number('usageLimit'),
                active: $('active').checked,
            },
        });
        showAlert(flashBox, 'success', 'Đã lưu chương trình khuyến mãi.');
        reset();
        await load();
    } catch (error) {
        showAlert(flashBox, 'danger', error.message);
    } finally {
        saveBtn.disabled = false;
    }
});

document.addEventListener('click', async (event) => {
    const edit = event.target.closest('.edit');
    const del = event.target.closest('.delete');
    if (edit) {
        const p = promotions.find((item) => String(item.id) === String(edit.dataset.id));
        if (!p) return;
        const fields = promotionToFormValues(p);
        ['promotionId', 'code', 'name', 'description', 'discountType', 'discountValue', 'minOrderAmount', 'maxDiscountAmount', 'startsAt', 'endsAt', 'usageLimit'].forEach((key) => {
            if ($(key)) $(key).value = fields[key];
        });
        $('active').checked = fields.active;
        $('code').focus();
    }
    if (del && confirm('Xóa chương trình khuyến mãi này?')) {
        try {
            await gql('mutation($id: ID!) { deletePromotion(id: $id) }', { id: del.dataset.id });
            if ($('promotionId').value === String(del.dataset.id)) reset();
            await load();
        } catch (error) {
            showAlert(flashBox, 'danger', error.message);
        }
    }
});

$('btnReset').addEventListener('click', reset);
if (user) load().catch((error) => showAlert(flashBox, 'danger', error.message));
