package com.example.easytravel.utils;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class HistoryUtils {
    private HistoryUtils() {}

    private static final Pattern URL = Pattern.compile("(https?://\\S+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOISE_LINES = Pattern.compile(
            "^(?:[-]{3,}|Context information is below.*|Given the context.*)$",
            Pattern.CASE_INSENSITIVE);

    /** 仅筛选最近 k 条 Assistant 回复 */
    public static String buildAssistantHistory(ChatMemory chatMemory,
                                               String conversationId,
                                               int k,
                                               int maxCharsPerLine) {
        if (chatMemory == null || conversationId == null || conversationId.isBlank()) return "";
        try {
            // ★ 这里就是 List<Message>，不要再 .messages()
            List<Message> msgs = chatMemory.get(conversationId);
            if (msgs == null || msgs.isEmpty()) return "";

            List<String> assistants = msgs.stream()
                    .filter(m -> m instanceof AssistantMessage)
                    .map(m -> ((AssistantMessage) m).getText())
                    .filter(s -> s != null && !s.isBlank())
                    .map(s -> URL.matcher(s).replaceAll(""))           // 去 URL
                    .map(s -> s.replaceAll("\\s+", " ").trim())        // 压空白
                    .filter(s -> !NOISE_LINES.matcher(s).find())       // 去模板噪声行
                    .map(s -> (maxCharsPerLine > 0 && s.length() > maxCharsPerLine)
                            ? s.substring(0, maxCharsPerLine) : s)     // 限每行长度
                    .collect(Collectors.toList());

            int size = assistants.size();
            if (size == 0) return "";
            int from = Math.max(0, size - k);
            return String.join("\n", assistants.subList(from, size));
        } catch (Exception ex) {
            return "";
        }
    }
}
