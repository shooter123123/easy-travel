package com.example.easytravel.advisor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.prompt.PromptTemplate;

import java.util.Map;

/**
 * ReReadingAdvisor：将用户输入改写为
 *   {Input}
 *   Read the question again: {Input}
 * 以实现 “Re-Reading (Re2)” 提示增强。
 */
@Slf4j
public class ReReadingAdvisor implements BaseAdvisor {

    private static final String DEFAULT_RE2_TEMPLATE = """
            {re2_input_query}
            Read the question again: {re2_input_query}
            """;

    private final String re2Template;
    private int order = 0;

    public ReReadingAdvisor() {
        this(DEFAULT_RE2_TEMPLATE);
    }

    public ReReadingAdvisor(String re2Template) {
        this.re2Template = re2Template;
    }

    /** 在进入后续 Advisor / 调用模型之前改写用户消息 */
    @Override
    public ChatClientRequest before(ChatClientRequest chatClientRequest, AdvisorChain advisorChain) {
        // 取“当前用户消息文本”（Spring AI 提供的便捷取法）
        String userText = chatClientRequest.prompt().getUserMessage().getText();

        // 用 PromptTemplate 渲染 Re2 模板
        String augmented = PromptTemplate.builder()
                .template(this.re2Template)
                .variables(Map.of("re2_input_query", userText))
                .build()
                .render();

        // 用 mutate() 生成一个新的请求，把用户消息替换为增强后的文本
        ChatClientRequest mutated = chatClientRequest.mutate()
                .prompt(chatClientRequest.prompt().augmentUserMessage(augmented))
                .build();

        log.debug("ReReadingAdvisor applied. original='{}' augmented='{}'", userText, augmented);
        return mutated;
    }

    /** 响应侧不做修改，直接透传（如需可在此做校验/打点） */
    @Override
    public ChatClientResponse after(ChatClientResponse chatClientResponse, AdvisorChain advisorChain) {
        return chatClientResponse;
    }

    @Override
    public String getName() {
        return this.getClass().getSimpleName();
    }

    /** 顺序值越小越先执行；可按需调整 */
    @Override
    public int getOrder() {
        return this.order;
    }

    public ReReadingAdvisor withOrder(int order) {
        this.order = order;
        return this;
    }

    @Override
    public String toString() {
        return getName();
    }
}
