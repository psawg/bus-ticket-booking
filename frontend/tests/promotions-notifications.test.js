import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { promotionToFormValues, safeInternalLink, toDateTimeLocalValue } from '../src/js/format.js';

describe('promotionToFormValues & toDateTimeLocalValue', () => {
    it('maps promotion.id to promotionId and normalizes datetime-local values', () => {
        const mapped = promotionToFormValues({
            id: 42,
            code: 'SAVE20',
            name: 'Giảm 20%',
            description: 'Ưu đãi cuối năm',
            discountType: 'PERCENT',
            discountValue: 20,
            minOrderAmount: 150000,
            maxDiscountAmount: 50000,
            startsAt: '2026-12-01T08:30:00.000000',
            endsAt: '2026-12-31 23:59:59',
            usageLimit: 100,
            active: true,
        });

        assert.equal(mapped.promotionId, '42');
        assert.equal(mapped.code, 'SAVE20');
        assert.equal(mapped.startsAt, '2026-12-01T08:30');
        assert.equal(mapped.endsAt, '2026-12-31T23:59');
        assert.equal(mapped.usageLimit, 100);
        assert.equal(mapped.active, true);
    });

    it('handles nullable fields safely when creating or editing unlimited promotions', () => {
        const mapped = promotionToFormValues({ id: 7, code: 'FREE', name: 'Test', active: false });
        assert.equal(mapped.promotionId, '7');
        assert.equal(mapped.startsAt, '');
        assert.equal(mapped.endsAt, '');
        assert.equal(mapped.usageLimit, '');
        assert.equal(mapped.active, false);
        assert.equal(toDateTimeLocalValue(null), '');
    });
});

describe('safeInternalLink', () => {
    it('accepts relative .html pages and rejects external or script URLs', () => {
        assert.equal(safeInternalLink('my-tickets.html'), 'my-tickets.html');
        assert.equal(safeInternalLink('my-tickets.html?tab=paid'), 'my-tickets.html?tab=paid');
        assert.equal(safeInternalLink('javascript:alert(1)'), null);
        assert.equal(safeInternalLink('https://evil.example/my-tickets.html'), null);
        assert.equal(safeInternalLink('//evil.example/a.html'), null);
        assert.equal(safeInternalLink(''), null);
        assert.equal(safeInternalLink(null), null);
    });
});
