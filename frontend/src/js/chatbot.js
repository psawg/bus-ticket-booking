import { gql } from './api.js';
import { escapeHtml } from './format.js';

const MAX_MESSAGE_LENGTH = 500;
const MAX_HISTORY_TURNS = 10;
const MAX_HISTORY_CONTENT_LENGTH = 1000;

const CHAT_MUTATION = `mutation($msg: String!, $history: [ChatTurnInput!]) { chatWithAssistant(message: $msg, history: $history) }`;

export function validateChatMessage(message) {
    const trimmed = (message ?? '').trim();
    if (!trimmed) return 'Vui lòng nhập câu hỏi!';
    if (trimmed.length > MAX_MESSAGE_LENGTH) return 'Câu hỏi quá dài, vui lòng rút ngắn!';
    return null;
}

// Chỉ giữ tối đa N lượt gần nhất gửi lên server và giới hạn độ dài mỗi lượt để tránh phình payload/token
export function trimHistory(history, maxTurns = MAX_HISTORY_TURNS) {
    const sliced = history.length > maxTurns ? history.slice(history.length - maxTurns) : history;
    return sliced.map((turn) => (turn.content && turn.content.length > MAX_HISTORY_CONTENT_LENGTH
        ? { ...turn, content: turn.content.slice(0, MAX_HISTORY_CONTENT_LENGTH) }
        : turn));
}

// Vẽ nút chat nổi + popup vào <div id="chatWidget">, theo đúng pattern renderNavbar() (navbar.js)
export function renderChatWidget() {
    const container = document.getElementById('chatWidget');
    if (!container) return;
    container.innerHTML = `
        <button id="chatToggleBtn" class="btn btn-primary rounded-circle shadow"
                style="position:fixed;bottom:24px;right:24px;width:56px;height:56px;z-index:1050;">
            <i class="bi bi-chat-dots-fill"></i>
        </button>
        <div id="chatPopup" class="card shadow d-none"
             style="position:fixed;bottom:90px;right:24px;width:340px;height:520px;min-width:280px;min-height:360px;max-width:90vw;max-height:85vh;z-index:1050;display:flex;flex-direction:column;resize:both;overflow:hidden;">
            <div class="card-header fw-bold flex-shrink-0">Trợ lý tư vấn chuyến đi</div>
            <div id="chatMessages" class="card-body" style="overflow-y:auto;flex:1 1 auto;min-height:0;"></div>
            <form id="chatForm" class="card-footer d-flex gap-2 flex-shrink-0">
                <input id="chatInput" type="text" class="form-control form-control-sm" placeholder="Hỏi về chuyến xe..." maxlength="${MAX_MESSAGE_LENGTH}">
                <button type="submit" class="btn btn-sm btn-primary">Gửi</button>
            </form>
        </div>`;
    wireChatEvents(container);
}

function appendMessage(list, role, text) {
    const bubble = document.createElement('div');
    bubble.className = role === 'user' ? 'text-end mb-2' : 'text-start mb-2';
    const bg = role === 'user' ? 'bg-primary text-white' : 'bg-light border';
    bubble.innerHTML = `<span class="d-inline-block rounded-3 px-2 py-1 ${bg}"
        style="white-space:pre-wrap;word-break:break-word;max-width:100%;">${escapeHtml(text)}</span>`;
    list.appendChild(bubble);
    list.scrollTop = list.scrollHeight;
}

function wireChatEvents(container) {
    const toggleBtn = container.querySelector('#chatToggleBtn');
    const popup = container.querySelector('#chatPopup');
    const form = container.querySelector('#chatForm');
    const input = container.querySelector('#chatInput');
    const messages = container.querySelector('#chatMessages');
    let history = []; // {role, content} các lượt trước đó trong phiên chat hiện tại (mất khi tải lại trang)

    toggleBtn.addEventListener('click', () => popup.classList.toggle('d-none'));

    form.addEventListener('submit', async (e) => {
        e.preventDefault();
        const message = input.value;
        const error = validateChatMessage(message);
        if (error) {
            appendMessage(messages, 'assistant', error);
            return;
        }
        const trimmedMessage = message.trim();
        appendMessage(messages, 'user', trimmedMessage);
        input.value = '';
        try {
            const data = await gql(CHAT_MUTATION, { msg: trimmedMessage, history });
            appendMessage(messages, 'assistant', data.chatWithAssistant);
            history = trimHistory([
                ...history,
                { role: 'user', content: trimmedMessage },
                { role: 'assistant', content: data.chatWithAssistant },
            ]);
        } catch {
            appendMessage(messages, 'assistant', 'Trợ lý đang bận, vui lòng thử lại sau!');
        }
    });
}
