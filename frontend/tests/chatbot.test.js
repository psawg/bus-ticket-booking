import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { validateChatMessage, trimHistory } from '../src/js/chatbot.js';

describe('chatbot validateChatMessage', () => {
    it('rejects blank message', () => {
        assert.equal(validateChatMessage('   '), 'Vui lòng nhập câu hỏi!');
    });

    it('rejects message over 500 chars', () => {
        assert.equal(validateChatMessage('a'.repeat(501)), 'Câu hỏi quá dài, vui lòng rút ngắn!');
    });

    it('accepts a normal question', () => {
        assert.equal(validateChatMessage('Có chuyến đi Đà Lạt cuối tuần không?'), null);
    });
});

describe('chatbot trimHistory', () => {
    it('keeps history as-is when at or under the cap', () => {
        const history = [{ role: 'user', content: 'a' }, { role: 'assistant', content: 'b' }];
        assert.deepEqual(trimHistory(history), history);
    });

    it('keeps only the most recent 10 turns when over the cap', () => {
        const history = Array.from({ length: 15 }, (_, i) => ({ role: 'user', content: `turn ${i}` }));
        const trimmed = trimHistory(history);
        assert.equal(trimmed.length, 10);
        assert.equal(trimmed[0].content, 'turn 5');
        assert.equal(trimmed[9].content, 'turn 14');
    });

    it('truncates individual turn content exceeding 1000 chars', () => {
        const history = [{ role: 'assistant', content: 'x'.repeat(1200) }];
        const trimmed = trimHistory(history);
        assert.equal(trimmed[0].content.length, 1000);
    });
});
