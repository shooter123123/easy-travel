package com.example.easytravel.controller;

import com.example.easytravel.service.TravelRAGService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/travel")
@RequiredArgsConstructor
public class TravelRAGController {

    private final TravelRAGService travelRAGService;

    /**
     * 旅游问答（RAG 模式，基于向量召回）
     * Header:
     *   - chatId: 必填（会话上下文）
     * Body:
     *   - prompt: 旅游相关问题（如“北京哪些景点适合三日游？”）
     */
    @PostMapping(value = "/rag", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> ragChat(HttpServletResponse response,
                                @RequestHeader("chatId") String chatId,
                                @RequestBody String prompt) {

        if (!StringUtils.hasText(prompt)) {
            return Flux.just("Prompt must not be blank.");
        }
        if (!StringUtils.hasText(chatId)) {
            return Flux.just("Header 'chatId' is required.");
        }

        response.setCharacterEncoding("UTF-8");
        response.setHeader("X-Accel-Buffering", "no");

        return travelRAGService.ragChat(chatId, prompt);
    }

}
