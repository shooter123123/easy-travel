package com.example.easytravel.service.impl;

import com.example.easytravel.service.TravelMcpService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.Arrays;
import java.util.List;

@Slf4j
@Service
public class TravelMcpServiceImpl implements TravelMcpService {

    private final ChatClient chatClient;      // 带记忆，用于最终回答
    private final ChatClient plannerClient;   // 不带记忆，只用于规划 tool 调用
    private final ToolCallbackProvider tools;
    private final ToolCallingManager toolCallingManager;
    private final ChatMemory chatMemory;

    public TravelMcpServiceImpl(
            @Qualifier("dashscopeChatModel") ChatModel chatModel,
            @Qualifier("systemPromptTemplate") PromptTemplate systemPromptTemplate,
            @Qualifier("GaoDeMcpPromptTemplate") PromptTemplate gaoDeMcpPromptTemplate,
            @Qualifier("Ticket12306McpPromptTemplate") PromptTemplate ticket12306McpPromptTemplate,
            SimpleLoggerAdvisor simpleLoggerAdvisor,
            @Qualifier("messageWindowChatMemory") ChatMemory chatMemory,
            ToolCallbackProvider tools,
            MessageChatMemoryAdvisor messageChatMemoryAdvisor,
            ToolCallingManager toolCallingManager
    ) {
        this.tools = tools;
        this.toolCallingManager = toolCallingManager;
        this.chatMemory = chatMemory;

        // 组装 system prompt
        String baseSystem = systemPromptTemplate.getTemplate();
        String gaoDemcpSystem = gaoDeMcpPromptTemplate.getTemplate();
        String ticket12306System = ticket12306McpPromptTemplate.getTemplate();
        String finalSystem = baseSystem + "\n" + gaoDemcpSystem + "\n" + ticket12306System;

        // ① 正式回答用：带 MessageChatMemoryAdvisor
        this.chatClient = ChatClient.builder(chatModel)
                .defaultSystem(finalSystem)
                .defaultAdvisors(simpleLoggerAdvisor, messageChatMemoryAdvisor)
                .defaultToolCallbacks(tools)
                .build();

        // ② 规划工具用：不带 MessageChatMemoryAdvisor（不写 DB）
        this.plannerClient = ChatClient.builder(chatModel)
                .defaultSystem(finalSystem)
                .defaultAdvisors(simpleLoggerAdvisor)
                .defaultToolCallbacks(tools)
                .build();

        logAllTools();
    }

    /**
     * 启动时打印当前注册的所有 ToolCallback（包括 MCP 工具和本地工具）
     */
    private void logAllTools() {
        ToolCallback[] callbacks = tools.getToolCallbacks();
        log.info("==== 注册的 ToolCallbacks 总数: {} ====", callbacks.length);

        Arrays.stream(callbacks).forEach(cb -> {
            var def = cb.getToolDefinition();
            String className = cb.getClass().getName();

            log.info("ToolCallback class = {}, name = {}, desc = {}",
                    className,
                    def.name(),
                    def.description());
        });

        log.info("==== ToolCallbacks 打印完毕 ====");
    }

    @Override
    public Flux<String> mcpChat(String chatId, String userPrompt) {
        final String convId = (chatId == null || chatId.isBlank()) ? "mcp-default" : chatId;
        log.debug("MCPChat(streaming) | convId='{}' | prompt='{}'", convId, userPrompt);

        // 用 Flux.defer 保证逻辑在订阅时执行
        return Flux.defer(() -> {

            // 1) 构建 ToolCallingChatOptions（手动执行工具）
            ToolCallingChatOptions chatOptions = ToolCallingChatOptions.builder()
                    .toolCallbacks(tools.getToolCallbacks())
                    .internalToolExecutionEnabled(false)
                    .build();

            // 2) 第一轮：用 plannerClient，只规划工具，不写入 ChatMemory/DB
            ChatResponse firstResponse = plannerClient
                    .prompt()
                    .user(userPrompt)
                    .options(chatOptions)
                    .call()
                    .chatResponse();

            if (firstResponse == null) {
                log.warn("First ChatResponse is null");
                return Flux.just("模型返回为空，请稍后重试。");
            }

            var output = firstResponse.getResult().getOutput();
            List<AssistantMessage.ToolCall> toolCalls = output.getToolCalls();
            String firstText = output.getText();
            log.debug("First toolCalls: {}", toolCalls);

            // 3) 没有工具调用：直接用带记忆的 chatClient 流式输出最终回答（只写一次 DB）
            if (toolCalls == null || toolCalls.isEmpty()) {
                log.debug("No tool calls, streaming normal response.");

                return chatClient
                        .prompt()
                        .user(userPrompt)
                        .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, convId))
                        .stream()
                        .content();   // Flux<String>
            }

            // 4) 有工具调用：手动执行工具（同步）
            ToolExecutionResult toolExecutionResult;
            try {
                toolExecutionResult = toolCallingManager.executeToolCalls(
                        new Prompt(userPrompt, chatOptions),
                        firstResponse
                );
                //在这里打印完整的工具调用过程
                logToolExecution(toolExecutionResult);
            }
            catch (Exception e) {
                log.error("Execute tool calls error: {}", e.getMessage(), e);
                // 失败兜底：直接流出一条错误信息 + 模型原始回答
                String fallback = "工具调用失败：" + e.getMessage() + "\n\n模型原始回答：\n" + firstText;
                return Flux.just(fallback);
            }

            // 5) 第二轮：把工具执行结果对话历史喂回带记忆的 chatClient，流式拿最终回答
            return chatClient
                    .prompt()
                    .messages(toolExecutionResult.conversationHistory())
                    .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, convId))
                    .stream()
                    .content();   // Flux<String>
        });
    }
    private void logToolExecution(ToolExecutionResult toolExecutionResult) {
        log.debug("==== ToolExecutionResult: returnDirect = {} ====",
                toolExecutionResult.returnDirect());

        toolExecutionResult.conversationHistory().forEach(msg -> {
            String type = msg.getMessageType().name();
            if (msg instanceof org.springframework.ai.chat.messages.UserMessage um) {
                log.debug("[History] USER: {}", um.getText());
            }
            else if (msg instanceof org.springframework.ai.chat.messages.AssistantMessage am) {
                List<AssistantMessage.ToolCall> tc = am.getToolCalls();
                if (tc != null && !tc.isEmpty()) {
                    log.debug("[History] ASSISTANT (toolCalls): {}", tc);
                }
                String text = am.getText();
                if (text != null && !text.isBlank()) {
                    log.debug("[History] ASSISTANT (text): {}", text);
                }
            }
            else if (msg instanceof org.springframework.ai.chat.messages.ToolResponseMessage trm) {
                log.debug("[History] TOOL_RESPONSE: {}", trm.getResponses());
            }
            else {
                log.debug("[History] {}: {}", type, msg);
            }
        });

        log.debug("==== ToolExecutionResult conversation history end ====");
    }

}
