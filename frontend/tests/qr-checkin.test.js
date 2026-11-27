import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
    classifyScanFeedback,
    parseQrTicketCode,
    shouldSkipDuplicateScan,
} from '../src/js/qr-checkin.js';

describe('parseQrTicketCode', () => {
    it('trích xuất đúng mã vé từ chuỗi chuẩn SGU-TICKET|<mã vé> kèm khoảng trắng và chữ thường', () => {
        assert.equal(parseQrTicketCode('SGU-TICKET|SGU-AB12CD'), 'SGU-AB12CD');
        assert.equal(parseQrTicketCode('  sgu-ticket| sgu-ab12cd  '), 'SGU-AB12CD');
    });

    it('chấp nhận mã vé thuần và chuẩn hóa chữ hoa', () => {
        assert.equal(parseQrTicketCode('  sgu-998877  '), 'SGU-998877');
    });

    it('trả về null với chuỗi rỗng, không phải chuỗi hoặc tiền tố thiếu mã vé', () => {
        assert.equal(parseQrTicketCode(''), null);
        assert.equal(parseQrTicketCode('   '), null);
        assert.equal(parseQrTicketCode('SGU-TICKET|   '), null);
        assert.equal(parseQrTicketCode(null), null);
        assert.equal(parseQrTicketCode(undefined), null);
    });
});

describe('shouldSkipDuplicateScan', () => {
    it('bỏ qua cùng mã vé trong cửa sổ 2500ms', () => {
        const lastScan = { code: 'SGU-AB12CD', at: 10_000 };
        assert.equal(shouldSkipDuplicateScan('sgu-ab12cd', lastScan, 11_500, 2500), true);
        assert.equal(shouldSkipDuplicateScan('SGU-AB12CD', lastScan, 12_499, 2500), true);
    });

    it('cho phép quét lại sau khi vượt quá 2500ms hoặc khi khác mã vé', () => {
        const lastScan = { code: 'SGU-AB12CD', at: 10_000 };
        assert.equal(shouldSkipDuplicateScan('SGU-AB12CD', lastScan, 12_500, 2500), false);
        assert.equal(shouldSkipDuplicateScan('SGU-OTHER1', lastScan, 10_100, 2500), false);
        assert.equal(shouldSkipDuplicateScan('SGU-AB12CD', null, 10_100, 2500), false);
    });
});

describe('classifyScanFeedback', () => {
    it('phân loại đúng VALID (cho phép check-in thủ công) và CHECKED_IN_OK', () => {
        const valid = classifyScanFeedback({ code: 'VALID', message: 'Hợp lệ' });
        assert.equal(valid.tone, 'valid');
        assert.equal(valid.canManualCheckIn, true);
        assert.equal(valid.sound, 'success');

        const ok = classifyScanFeedback({ code: 'CHECKED_IN_OK', message: 'Đã lên xe' });
        assert.equal(ok.tone, 'success');
        assert.equal(ok.canManualCheckIn, false);
        assert.equal(ok.sound, 'success');
    });

    it('phân loại cảnh báo đỏ và khóa check-in cho 5 trạng thái không hợp lệ', () => {
        const invalidCodes = ['ALREADY_CHECKED_IN', 'CANCELLED', 'UNPAID', 'WRONG_TRIP', 'NOT_FOUND'];
        for (const code of invalidCodes) {
            const fb = classifyScanFeedback({ code, message: 'Lỗi kiểm thử' });
            assert.equal(fb.tone, 'danger', `Mong đợi danger cho ${code}`);
            assert.equal(fb.canManualCheckIn, false, `Không cho phép check-in cho ${code}`);
            assert.equal(fb.sound, 'error', `Phát âm báo lỗi cho ${code}`);
            assert.doesNotMatch(fb.title, /\b(ALREADY_CHECKED_IN|CANCELLED|UNPAID|WRONG_TRIP|NOT_FOUND)\b/);
        }
    });
});
