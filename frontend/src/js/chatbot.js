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

// Vẽ nút chat nổi + popup sáng sủa vào <div id="chatWidget">
export function renderChatWidget() {
    const container = document.getElementById('chatWidget');
    if (!container) return;
    container.innerHTML = `
        <button id="chatToggleBtn" type="button" class="chat-fab" title="Trợ lý AI tư vấn chuyến đi" aria-label="Mở trợ lý tư vấn chuyến đi">
            <i class="bi bi-chat-dots-fill"></i>
        </button>
        <div id="chatPopup" class="chat-window d-none" role="dialog" aria-label="Trợ lý tư vấn chuyến đi">
            <div class="chat-window-header">
                <div class="d-flex align-items-center gap-2">
                    <span class="d-inline-flex align-items-center justify-content-center rounded-circle bg-white bg-opacity-25" style="width:32px;height:32px;">
                        <i class="bi bi-stars"></i>
                    </span>
                    <div>
                        <div class="fw-bold small lh-sm">Trợ lý AI SGU Bus</div>
                        <div style="font-size:0.72rem;opacity:0.88;">Tư vấn lịch trình & giá vé tức thì</div>
                    </div>
                </div>
                <button type="button" id="chatCloseBtn" class="btn btn-sm text-white p-1 border-0" aria-label="Thu gọn khung chat">
                    <i class="bi bi-x-lg"></i>
                </button>
            </div>
            <div id="chatMessages" class="chat-window-body">
                <div class="text-start mb-2">
                    <span class="chat-bubble chat-bubble-ai">Xin chào! Tôi có thể giúp bạn tìm chuyến xe, tra giá vé hoặc tư vấn chính sách hoàn hủy.</span>
                </div>
            </div>
            <form id="chatForm" class="chat-window-footer d-flex gap-2">
                <input id="chatInput" type="text" class="form-control form-control-sm" placeholder="Hỏi về tuyến xe, giờ chạy..." maxlength="${MAX_MESSAGE_LENGTH}">
                <button type="submit" class="btn btn-sm btn-primary px-3 fw-semibold" aria-label="Gửi tin nhắn">
                    <i class="bi bi-send-fill me-1"></i>Gửi
                </button>
            </form>
        </div>`;
    wireChatEvents(container);
}

function appendMessage(list, role, text) {
    const bubble = document.createElement('div');
    bubble.className = role === 'user' ? 'text-end mb-2' : 'text-start mb-2';
    const bubbleClass = role === 'user' ? 'chat-bubble chat-bubble-user' : 'chat-bubble chat-bubble-ai';
    bubble.innerHTML = `<span class="${bubbleClass}">${escapeHtml(text)}</span>`;
    list.appendChild(bubble);
    list.scrollTop = list.scrollHeight;
}

function wireChatEvents(container) {
    const toggleBtn = container.querySelector('#chatToggleBtn');
    const closeBtn = container.querySelector('#chatCloseBtn');
    const popup = container.querySelector('#chatPopup');
    const form = container.querySelector('#chatForm');
    const input = container.querySelector('#chatInput');
    const messages = container.querySelector('#chatMessages');
    let history = [];

    toggleBtn.addEventListener('click', () => {
        popup.classList.toggle('d-none');
        if (!popup.classList.contains('d-none')) input.focus();
    });
    closeBtn?.addEventListener('click', () => popup.classList.add('d-none'));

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
