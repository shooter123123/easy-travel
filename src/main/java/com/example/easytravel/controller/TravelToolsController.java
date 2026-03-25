package com.example.easytravel.controller;

import com.example.easytravel.service.TravelToolsService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/travel")
@RequiredArgsConstructor
public class TravelToolsController {
    private final TravelToolsService travelToolsService;

    @PostMapping(value = "/tool-call",produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> toolCall(HttpServletResponse response,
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
        return travelToolsService.toolCall(chatId,prompt);
    }
}
