package com.example.easytravel.controller;

import com.example.easytravel.service.TravelMcpService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;


@RestController
@RequestMapping("/travel")
@RequiredArgsConstructor
public class TravelMcpController {

    private final TravelMcpService travelMcpService;

    @PostMapping(
            value = "/mcp",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE
    )
    public Flux<String> mcpChatStream(@RequestHeader("chatId") String chatId,
                                      @RequestBody String prompt) {
        if (!StringUtils.hasText(prompt)) {
            return Flux.just("Prompt must not be blank.");
        }
        if (!StringUtils.hasText(chatId)) {
            return Flux.just("Header 'chatId' is required.");
        }
        return travelMcpService.mcpChat(chatId, prompt);
    }

}
