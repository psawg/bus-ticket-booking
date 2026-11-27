import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
    calculateRefundPercentLabel,
    formatRefundBankSummary,
    normalizeAccountNumber,
    validateCancelReason,
    validateRefundBankInput,
    validateRefundNote,
} from '../src/js/refund-policy.js';

describe('refund-policy helpers', () => {
    it('accepts valid 3-field bank info and optional reason', () => {
        const errors = validateRefundBankInput({
            refundBankName: 'Vietcombank',
            refundAccountNumber: '0123 456 789',
            refundAccountHolder: 'NGUYEN VAN KHACH',
            reason: 'Đổi lịch đi công tác',
        });
        assert.deepEqual(errors, []);
        assert.equal(normalizeAccountNumber(' 0123 456 789 '), '0123456789');
    });

    it('rejects missing or invalid bank fields and overly long reason', () => {
        const errors = validateRefundBankInput({
            refundBankName: ' ',
            refundAccountNumber: '123',
            refundAccountHolder: 'A',
            reason: 'x'.repeat(256),
        });
        assert.equal(errors.length, 4);
    });

    it('validates cancel reason and optional refund note max length 255', () => {
        assert.equal(validateCancelReason(''), null);
        assert.equal(validateCancelReason('Lý do hợp lệ'), null);
        assert.ok(validateCancelReason('a'.repeat(256)));

        assert.equal(validateRefundNote(''), null);
        assert.equal(validateRefundNote('FT261128000123'), null);
        assert.ok(validateRefundNote('b'.repeat(256)));
    });

    it('formats refund bank summary and calculates refund percentage label', () => {
        assert.equal(
            formatRefundBankSummary({
                refundBankName: 'MB Bank',
                refundAccountNumber: '0987654321',
                refundAccountHolder: 'NGUYEN VAN A',
            }),
            'MB Bank · 0987654321 · NGUYEN VAN A'
        );
        assert.equal(formatRefundBankSummary({}), '');

        assert.equal(calculateRefundPercentLabel({ totalPrice: 200000, refundAmount: 200000 }), '100%');
        assert.equal(calculateRefundPercentLabel({ totalPrice: 200000, refundAmount: 140000 }), '70%');
        assert.equal(calculateRefundPercentLabel({ totalPrice: 200000, refundAmount: 0 }), '0%');
    });
});
