package com.example.easytravel.service;

import reactor.core.publisher.Flux;

public interface TravelMcpService {

    /**
     * 基于 MCP 的旅游 Agent 对话（流式输出）
     */
    Flux<String> mcpChat(String chatId, String prompt);
}
