package com.example.easytravel.service.impl;

import com.example.easytravel.service.TravelToolsService;
import com.example.easytravel.tools.ToolsInit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Slf4j
@Service
@RequiredArgsConstructor
public class TravelToolsServiceImpl implements TravelToolsService {

    /** 你项目里已经配置好的 ChatClient（可以在构造时挂默认 advisors） */
    private final ChatClient chatClient;

    /** 集中注册的工具清单（List<ToolCallback>） */
    private final ToolsInit toolsInit;

    /** 记忆顾问（用于注入/回写对话历史） */
    private final MessageChatMemoryAdvisor messageChatMemoryAdvisor;

    @Override
    public Flux<String> toolCall(String chatId, String prompt) {
        if (prompt == null || prompt.isBlank()) {
            return Flux.just("[ERROR] prompt 不能为空");
        }

        // ✅ 自动工具编排：开启 internalToolExecutionEnabled(true)
        ChatOptions options = ToolCallingChatOptions.builder()
                .toolCallbacks(toolsInit.getTools())
                .internalToolExecutionEnabled(true) // 让模型自动决定并调工具
                .build();

        Prompt userPrompt = new Prompt(prompt, options);

        // 一次流式调用：模型需要时会自动发起 tool-call，拿到结果后继续生成最终回答
        return chatClient
                .prompt(userPrompt)
                .advisors(spec -> spec
                        .advisors(messageChatMemoryAdvisor)           // 开启记忆
                        .param(ChatMemory.CONVERSATION_ID, chatId))  // 绑定会话ID
                .stream()
                .content()
                .onErrorResume(e -> {
                    log.error("stream(auto-tool) error: {}", e.getMessage(), e);
                    return Flux.just("[ERROR] " + e.getMessage());
                });
    }
}

