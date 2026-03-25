package com.example.easytravel.controller;

import com.example.easytravel.dto.ChatResponseDTO;
import com.example.easytravel.service.WebSearchService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/travel")
@RequiredArgsConstructor
public class TavilyWebSearchController {

    private final WebSearchService webSearch;

    @PostMapping("/search")
    public Flux<ChatResponseDTO> search(
            HttpServletResponse response,
            @RequestHeader("chatId") String chatId,
            @Validated @RequestBody String prompt
    ) {

        response.setCharacterEncoding("UTF-8");
        return webSearch.chat(chatId,prompt);
    }
}
