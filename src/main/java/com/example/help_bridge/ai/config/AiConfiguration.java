package com.example.help_bridge.ai.config;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
public class AiConfiguration {
    @Bean(destroyMethod = "close")
    @Conditional(GeminiApiKeyConfigured.class)
    Client geminiClient(@Value("${spring.ai.google.genai.api-key}") String apiKey) {
        return Client.builder()
                .apiKey(apiKey.strip())
                .vertexAI(false)
                .httpOptions(HttpOptions.builder().timeout(15_000).build())
                .build();
    }

    @Bean
    @Conditional(GeminiApiKeyConfigured.class)
    ChatModel geminiPhotoChatModel(Client geminiClient, @Value("${spring.ai.google.genai.chat.model}") String model) {
        var options = GoogleGenAiChatOptions.builder()
                .model(model)
                .responseMimeType("application/json")
                .build();
        return GoogleGenAiChatModel.builder().genAiClient(geminiClient).options(options).build();
    }

    @Bean
    ChatClient photoAnalysisChatClient(ObjectProvider<ChatModel> models) {
        return ChatClient.create(models.getIfAvailable(() -> prompt -> {
            throw new IllegalStateException("Gemini API key is missing");
        }));
    }

    static class GeminiApiKeyConfigured implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return StringUtils.hasText(context.getEnvironment().getProperty("spring.ai.google.genai.api-key"));
        }
    }
}
