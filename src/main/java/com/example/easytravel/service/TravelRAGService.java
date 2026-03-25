package com.example.easytravel.service;

import reactor.core.publisher.Flux;

public interface TravelRAGService {
    Flux<String> ragChat(String chatId, String prompt);
}
