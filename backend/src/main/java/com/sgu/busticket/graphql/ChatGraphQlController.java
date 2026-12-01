package com.sgu.busticket.graphql;

import com.sgu.busticket.service.ChatAssistantService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Controller
public class ChatGraphQlController {

    static final int MAX_MESSAGE_LENGTH = 500;
    static final int MAX_HISTORY_TURNS = ChatAssistantService.MAX_HISTORY_TURNS;
    static final int MAX_HISTORY_CONTENT_LENGTH = ChatAssistantService.MAX_HISTORY_CONTENT_LENGTH;
    private static final long RATE_WINDOW_MS = 60_000L;
    private static final int MAX_TRACKED_CLIENTS = 2048;

    public record ChatTurnInput(String role, String content) {
    }

    private final ChatAssistantService chatAssistantService;
    private final int maxRequestsPerMinute;
    private final ConcurrentHashMap<String, Deque<Long>> requestWindows = new ConcurrentHashMap<>();

    public ChatGraphQlController(ChatAssistantService chatAssistantService) {
        this(chatAssistantService, 30);
    }

    @Autowired
    public ChatGraphQlController(ChatAssistantService chatAssistantService,
                                 @Value("${app.chat.max-requests-per-minute:30}") int maxRequestsPerMinute) {
        this.chatAssistantService = chatAssistantService;
        this.maxRequestsPerMinute = maxRequestsPerMinute;
    }

    @MutationMapping
    public String chatWithAssistant(@Argument String message, @Argument List<ChatTurnInput> history) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập câu hỏi!");
        }
        if (message.length() > MAX_MESSAGE_LENGTH) {
            throw new IllegalArgumentException("Câu hỏi quá dài, vui lòng rút ngắn!");
        }
        List<ChatAssistantService.ChatTurn> turns = validateAndMapHistory(history);
        enforceRateLimit();
        return chatAssistantService.ask(message.trim(), turns);
    }

    private List<ChatAssistantService.ChatTurn> validateAndMapHistory(List<ChatTurnInput> history) {
        if (history == null || history.isEmpty()) {
            return List.of();
        }
        if (history.size() > MAX_HISTORY_TURNS) {
            throw new IllegalArgumentException("Lịch sử hội thoại vượt quá giới hạn cho phép (tối đa " + MAX_HISTORY_TURNS + " lượt)!");
        }
        List<ChatAssistantService.ChatTurn> turns = new ArrayList<>(history.size());
        for (ChatTurnInput item : history) {
            if (item == null || item.role() == null
                    || (!"user".equals(item.role()) && !"assistant".equals(item.role()))) {
                throw new IllegalArgumentException("Vai trò trong lịch sử hội thoại không hợp lệ!");
            }
            if (item.content() == null || item.content().isBlank()) {
                throw new IllegalArgumentException("Nội dung lịch sử hội thoại không được để trống!");
            }
            if (item.content().length() > MAX_HISTORY_CONTENT_LENGTH) {
                throw new IllegalArgumentException("Nội dung lịch sử hội thoại quá dài (tối đa " + MAX_HISTORY_CONTENT_LENGTH + " ký tự)!");
            }
            turns.add(new ChatAssistantService.ChatTurn(item.role(), item.content()));
        }
        return turns;
    }

    private void enforceRateLimit() {
        if (maxRequestsPerMinute <= 0) {
            return;
        }
        String clientKey = resolveClientIp();
        long now = System.currentTimeMillis();
        if (requestWindows.size() > MAX_TRACKED_CLIENTS) {
            requestWindows.entrySet().removeIf(entry -> {
                Deque<Long> q = entry.getValue();
                synchronized (q) {
                    return q.isEmpty() || now - q.peekLast() > RATE_WINDOW_MS;
                }
            });
        }
        Deque<Long> timestamps = requestWindows.computeIfAbsent(clientKey, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() > RATE_WINDOW_MS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequestsPerMinute) {
                throw new IllegalStateException("Bạn đang gửi tin nhắn quá nhanh, vui lòng đợi ít giây rồi thử lại!");
            }
            timestamps.addLast(now);
        }
    }

    private String resolveClientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest req = attrs.getRequest();
            if (req != null && req.getRemoteAddr() != null) {
                return req.getRemoteAddr();
            }
        }
        return "local";
    }
}
