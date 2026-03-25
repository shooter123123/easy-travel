package com.example.easytravel.service.impl;

import com.example.easytravel.advisor.ReReadingAdvisor;
import com.example.easytravel.service.TravelChatService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import com.alibaba.cloud.ai.dashscope.api.DashScopeResponseFormat;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;

@Service
public class TravelChatServiceImpl implements TravelChatService {

    private final ChatClient dashScopeChatClient;
    public TravelChatServiceImpl(
            SimpleLoggerAdvisor simpleLoggerAdvisor,
            ReReadingAdvisor reReadingAdvisor,
            MessageChatMemoryAdvisor messageChatMemoryAdvisor,
            ChatModel chatModel, // 建议让 DashScope 的 ChatModel 标 @Primary
            @Qualifier("systemPromptTemplate") PromptTemplate systemPromptTemplate
    ) {
        this.dashScopeChatClient = ChatClient.builder(chatModel)
                .defaultSystem(systemPromptTemplate.getTemplate()) // ← 使用你已有的 System Prompt
                .defaultAdvisors(simpleLoggerAdvisor, reReadingAdvisor,messageChatMemoryAdvisor)
                .build();
    }

    @Override
    public Flux<String> chat(String chatId, String userPrompt) {
        var runtimeOptions = DashScopeChatOptions.builder()
                .withTemperature(0.4) // 规划更稳
                .withResponseFormat(DashScopeResponseFormat.builder()
                        .type(DashScopeResponseFormat.Type.TEXT)
                        .build())
                .build();

        return dashScopeChatClient
                .prompt()
                .options(runtimeOptions)
                .user(userPrompt) // 系统提示在 defaultSystem 里，用户段在此
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, chatId))
                .stream()
                .content();
    }
}
