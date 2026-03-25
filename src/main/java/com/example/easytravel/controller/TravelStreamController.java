package com.example.easytravel.controller;

import com.example.easytravel.service.TravelChatService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/travel")
@RequiredArgsConstructor
public class TravelStreamController {

    private final TravelChatService travelChatService;

    /**
     * 流式聊天（SSE）
     * Body:
     *   - 纯文本 prompt
     */
    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chatSse(HttpServletResponse response,
                                @RequestHeader("chatId") String chatId,
                                @RequestBody String prompt) {

        // 基础校验
        if (!StringUtils.hasText(prompt)) {
            return Flux.just("Prompt must not be blank.");
        }
        if (!StringUtils.hasText(chatId)) {
            return Flux.just("Header 'chatId' is required.");
        }

        // 推荐关闭反代缓冲（如有 Nginx），并统一编码
        response.setCharacterEncoding("UTF-8");
        response.setHeader("X-Accel-Buffering", "no");

        // 直接调用你现有的 TravelChatService#chat（流式返回）
        return travelChatService.chat(chatId,prompt);
    }
}