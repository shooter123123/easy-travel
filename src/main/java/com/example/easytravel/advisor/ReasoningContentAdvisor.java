package com.example.easytravel.advisor;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Objects;

public class ReasoningContentAdvisor implements BaseAdvisor {

    private final int order;
    private final boolean enabled;
    private final String reasoningKey;
    private final boolean guardNullStrings;

    public ReasoningContentAdvisor(Integer order) {
        this(order, true, "reasoningContent", true);
    }

    public ReasoningContentAdvisor(Integer order, boolean enabled, String reasoningKey, boolean guardNullStrings) {
        this.order = (order != null ? order : 0);
        this.enabled = enabled;
        this.reasoningKey = (reasoningKey != null ? reasoningKey : "reasoningContent");
        this.guardNullStrings = guardNullStrings;
    }

    @Override
    public int getOrder() { return this.order; }

    @Override
    public ChatClientRequest before(ChatClientRequest req, AdvisorChain chain) { return req; }

    @Override
    public ChatClientResponse after(ChatClientResponse respWrapper, AdvisorChain chain) {
        if (!enabled) {
            return respWrapper;
        }

        ChatResponse resp = respWrapper.chatResponse();
        if (resp == null || resp.getResults() == null || resp.getResults().isEmpty()) {
            return respWrapper;
        }

        List<Generation> thinkGenerations = resp.getResults().stream()
                .map(gen -> {
                    AssistantMessage out = gen.getOutput();
                    Object rcObj = (out.getMetadata() != null
                            ? out.getMetadata().get(reasoningKey)
                            : null);
                    String rc = (rcObj == null) ? "" : rcObj.toString();
                    boolean hasRC = StringUtils.hasText(rc);

                    if (guardNullStrings && hasRC) {
                        String trimmed = rc.trim();
                        if ("null".equalsIgnoreCase(trimmed)
                                || "{}".equals(trimmed)
                                || "[]".equals(trimmed)) {
                            hasRC = false;
                        }
                    }

                    String newText = hasRC
                            ? String.format("<think>%s</think>%s", rc, out.getText())
                            : out.getText();

                    AssistantMessage newMsg = new AssistantMessage(
                            newText,
                            out.getMetadata(),
                            out.getToolCalls(),
                            out.getMedia()
                    );

                    return new Generation(newMsg, gen.getMetadata());
                })
                .toList();

        ChatResponse newResp = ChatResponse.builder()
                .from(resp)
                .generations(thinkGenerations)
                .build();

        return ChatClientResponse.builder()
                .context(respWrapper.context())
                .chatResponse(newResp)
                .build();
    }

}
