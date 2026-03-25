package com.example.easytravel.service;

import reactor.core.publisher.Flux;

public interface TravelChatService {
    Flux<String> chat(String chatId, String userPrompt);
}
