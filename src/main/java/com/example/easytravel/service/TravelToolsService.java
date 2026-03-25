package com.example.easytravel.service;

import reactor.core.publisher.Flux;

public interface TravelToolsService {

    Flux<String> toolCall(String chatId,String prompt);
}
