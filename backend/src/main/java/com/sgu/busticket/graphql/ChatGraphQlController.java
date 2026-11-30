package com.sgu.busticket.graphql;

import com.sgu.busticket.service.ChatAssistantService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

import java.util.List;

@Controller
public class ChatGraphQlController {

    static final int MAX_MESSAGE_LENGTH = 500;

    public record ChatTurnInput(String role, String content) {
    }

    private final ChatAssistantService chatAssistantService;

    public ChatGraphQlController(ChatAssistantService chatAssistantService) {
        this.chatAssistantService = chatAssistantService;
    }

    @MutationMapping
    public String chatWithAssistant(@Argument String message, @Argument List<ChatTurnInput> history) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập câu hỏi!");
        }
        if (message.length() > MAX_MESSAGE_LENGTH) {
            throw new IllegalArgumentException("Câu hỏi quá dài, vui lòng rút ngắn!");
        }
        List<ChatAssistantService.ChatTurn> turns = history == null ? List.of()
                : history.stream().map(h -> new ChatAssistantService.ChatTurn(h.role(), h.content())).toList();
        return chatAssistantService.ask(message.trim(), turns);
    }
}
