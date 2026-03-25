package com.example.easytravel.service.impl;

import com.example.easytravel.dto.TavilyUsageResponse;
import com.example.easytravel.service.TavilyUsageService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

@Service
@RequiredArgsConstructor
public class TavilyUsageServiceImpl implements TavilyUsageService {

    @Value("${tavily.api-key}")
    private String apiKey;

    private final WebClient.Builder webClientBuilder;

    @Override
    public TavilyUsageResponse getUsage() {
        WebClient client = webClientBuilder
                .baseUrl("https://api.tavily.com")
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .build();

        return client.get()
                .uri("/usage")
                .retrieve()
                .bodyToMono(TavilyUsageResponse.class)
                .block(); // 简单起见直接阻塞，若全链路响应式可返回 Mono
    }
}
