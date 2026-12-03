package com.sgu.busticket.service;

import com.sgu.busticket.config.TimeConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatAssistantServiceTest {

    private static final String REAL_KEY = "real-api-key-123";

    private ChatClient.Builder builder;
    private ChatClient chatClient;
    private ChatClient.ChatClientRequestSpec requestSpec;
    private ChatClient.CallResponseSpec callResponseSpec;
    private TripSearchTool tripSearchTool;
    private Clock clock;

    @BeforeEach
    void setUp() {
        builder = mock(ChatClient.Builder.class);
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        tripSearchTool = mock(TripSearchTool.class);
        clock = Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), TimeConfig.VIETNAM_ZONE);

        when(builder.defaultSystem(any(String.class))).thenReturn(builder);
        when(builder.defaultTools(any(Object[].class))).thenReturn(builder);
        when(builder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(any(String.class))).thenReturn(requestSpec);
        when(requestSpec.messages(any(List.class))).thenReturn(requestSpec);
        when(requestSpec.user(any(String.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
    }

    @Test
    void ask_returnsAiReply_whenCallSucceeds() {
        when(callResponseSpec.content()).thenReturn("Có 3 chuyến đi Đà Lạt ngày mai.");

        ChatAssistantService service = new ChatAssistantService(builder, tripSearchTool, clock, REAL_KEY);

        assertThat(service.ask("Có chuyến đi Đà Lạt không?", List.of())).isEqualTo("Có 3 chuyến đi Đà Lạt ngày mai.");
        verify(builder).defaultTools(tripSearchTool);
        verify(requestSpec).user("Có chuyến đi Đà Lạt không?");
    }

    @Test
    void ask_includesTodaysDateInPerCallSystemContext() {
        when(callResponseSpec.content()).thenReturn("...");

        ChatAssistantService service = new ChatAssistantService(builder, tripSearchTool, clock, REAL_KEY);
        service.ask("Có chuyến nào ngày mai không?", List.of());

        verify(requestSpec).system(contains("Thứ Hai"));
        verify(requestSpec).system(contains("2026-11-30"));
        assertThat(ChatAssistantService.SYSTEM_PROMPT)
                .contains("nhiều nhà xe")
                .contains("departureDate");
    }

    @Test
    void ask_returnsFallbackMessage_whenChatClientThrows() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("429 rate limited"));

        ChatAssistantService service = new ChatAssistantService(builder, tripSearchTool, clock, REAL_KEY);

        assertThat(service.ask("Có chuyến đi Đà Lạt không?", List.of())).isEqualTo(ChatAssistantService.FALLBACK_MESSAGE);
    }

    @Test
    void ask_skipsNetworkCall_whenApiKeyIsStillThePlaceholder() {
        ChatAssistantService service = new ChatAssistantService(
                builder, tripSearchTool, clock, ChatAssistantService.MISSING_KEY_PLACEHOLDER);

        String reply = service.ask("Có chuyến đi Đà Lạt không?", List.of());

        assertThat(reply).isEqualTo(ChatAssistantService.NOT_CONFIGURED_MESSAGE);
        verify(chatClient, never()).prompt();
    }

    @Test
    void ask_skipsNetworkCall_whenApiKeyIsBlankOrSampleXxxx() {
        for (String invalidKey : List.of("", "   ", "xxxx", "XXXX")) {
            ChatAssistantService service = new ChatAssistantService(builder, tripSearchTool, clock, invalidKey);
            assertThat(service.ask("Có chuyến đi Đà Lạt không?", List.of()))
                    .isEqualTo(ChatAssistantService.NOT_CONFIGURED_MESSAGE);
        }
        verify(chatClient, never()).prompt();
    }

    @Test
    void ask_passesHistoryAsMessages_inOrder() {
        when(callResponseSpec.content()).thenReturn("...");
        List<ChatAssistantService.ChatTurn> history = List.of(
                new ChatAssistantService.ChatTurn("user", "Có chuyến đi Đà Lạt không?"),
                new ChatAssistantService.ChatTurn("assistant", "Có 3 chuyến."));

        ChatAssistantService service = new ChatAssistantService(builder, tripSearchTool, clock, REAL_KEY);
        service.ask("Còn chuyến nào rẻ hơn không?", history);

        verify(requestSpec).messages(List.of(
                new UserMessage("Có chuyến đi Đà Lạt không?"),
                new AssistantMessage("Có 3 chuyến.")));
    }

    @Test
    void ask_capsHistoryAtTenMostRecentTurns() {
        when(callResponseSpec.content()).thenReturn("...");
        List<ChatAssistantService.ChatTurn> longHistory = java.util.stream.IntStream.range(0, 15)
                .mapToObj(i -> new ChatAssistantService.ChatTurn(i % 2 == 0 ? "user" : "assistant", "turn " + i))
                .toList();

        ChatAssistantService service = new ChatAssistantService(builder, tripSearchTool, clock, REAL_KEY);
        service.ask("Câu hỏi mới", longHistory);

        verify(requestSpec).messages(org.mockito.ArgumentMatchers.argThat((List<Message> passed) -> passed.size() == 10
                && passed.get(0).getText().equals("turn 5")));
    }
}
