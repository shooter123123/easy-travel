package com.example.easytravel.service.impl;

import com.example.easytravel.service.TravelRAGService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import java.util.Map;


import static com.example.easytravel.utils.HistoryUtils.buildAssistantHistory;

@Slf4j
@Service
public class TravelRAGServiceImpl implements TravelRAGService {

    private final ChatClient ragClient;          // 生成端（挂记忆/日志）
    private final ChatClient rewriteClient;      // 查询重写端（轻量，不挂顾问）
    private final PromptTemplate rewritePrompt;  // 查询重写 Prompt
    private final VectorStore vectorStore;
    private final ChatMemory chatMemory;         // 显式注入 ChatMemory，便于读取历史

    // 最近多少条消息参与重写（用户+助手混合计数）
    private static final int HISTORY_TURNS_FOR_REWRITE = 6;

    public TravelRAGServiceImpl(
            @Qualifier("dashscopeChatModel") ChatModel chatModel,
            @Qualifier("systemPromptTemplate") PromptTemplate systemPromptTemplate,
            @Qualifier("pgVectorStore") VectorStore vectorStore,
            SimpleLoggerAdvisor simpleLoggerAdvisor,
            @Qualifier("rewriteChatClient") ChatClient rewriteClient,
            @Qualifier("rewritePromptTemplate") PromptTemplate rewritePrompt,
            @Qualifier("messageWindowChatMemory") ChatMemory chatMemory,
            MessageChatMemoryAdvisor messageChatMemoryAdvisor
    ) {
        this.vectorStore = vectorStore;
        this.rewriteClient = rewriteClient;
        this.rewritePrompt = rewritePrompt;
        this.chatMemory = chatMemory;

        this.ragClient = ChatClient.builder(chatModel)
                .defaultSystem(systemPromptTemplate.getTemplate())
                .defaultAdvisors(simpleLoggerAdvisor, messageChatMemoryAdvisor)
                .build();
    }

    @Override
    public Flux<String> ragChat(String chatId, String userPrompt) {


        final String convId = (chatId == null || chatId.isBlank()) ? "default" : chatId;
        final String rewritten = rewriteQuerySafe(convId, userPrompt);
        log.debug("QueryRewrite | convId='{}' | original='{}' | rewritten='{}'", convId, userPrompt, rewritten);

        var qaAdvisor = QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(
                        SearchRequest.builder()
                                .query(rewritten)
                                .topK(3)
                                .build()
                )
                .build();

        return ragClient
                .prompt()
                .user(userPrompt)
                .advisors(spec -> spec
                        .param(ChatMemory.CONVERSATION_ID, convId)
                        .advisors(qaAdvisor)
                )
                .stream()
                .content();
    }

    /** 查询重写：失败回退原问题 */
    private String rewriteQuerySafe(String conversationId, String originalQuestion) {
        try {
            String raw = (originalQuestion == null) ? "" : originalQuestion.trim();
            raw = raw.replaceAll("^User message:\\s*", "").replaceAll("^\"|\"$", "");

            String history = buildAssistantHistory(chatMemory, conversationId, /*k=*/6, /*maxCharsPerLine=*/300);
            String promptText = rewritePrompt.render(Map.of(
                    "query", raw,
                    "history", history,
                    "history_turns", String.valueOf(HISTORY_TURNS_FOR_REWRITE)
            ));
            System.out.println("promptText" + promptText);
            String out = rewriteClient
                    .prompt()
                    .user(promptText)
                    .call()
                    .content();

            if (out == null) return originalQuestion;

            out = out.trim()
                    .replaceFirst("^改写查询[:：]\\s*", "")
                    .replaceFirst("^(1\\.|-\\s*)", "")
                    .split("\\R")[0]
                    .replaceAll("\\s+", " ")
                    .trim();
            System.out.println("out" + out);
            return out.isEmpty() ? originalQuestion : out;
        } catch (Exception e) {
            log.warn("Query rewrite failed, fallback to original. reason={}", e.toString());
            return originalQuestion;
        }
    }
}
