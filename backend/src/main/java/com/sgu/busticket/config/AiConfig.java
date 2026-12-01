package com.sgu.busticket.config;

import com.sgu.busticket.service.ChatAssistantService;
import org.springframework.ai.model.google.genai.autoconfigure.chat.GoogleGenAiConnectionProperties;
import org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiEmbeddingConnectionProperties;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    // Bảo vệ lúc khởi động: nếu .env khai báo rỗng GEMINI_API_KEY= thì gán lại placeholder để Spring AI không văng lỗi tạo bean
    @Bean
    public static BeanPostProcessor genaiApiKeyFallbackPostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof GoogleGenAiConnectionProperties props
                        && (props.getApiKey() == null || props.getApiKey().isBlank())) {
                    props.setApiKey(ChatAssistantService.MISSING_KEY_PLACEHOLDER);
                }
                if (bean instanceof GoogleGenAiEmbeddingConnectionProperties props
                        && (props.getApiKey() == null || props.getApiKey().isBlank())) {
                    props.setApiKey(ChatAssistantService.MISSING_KEY_PLACEHOLDER);
                }
                return bean;
            }
        };
    }
}
