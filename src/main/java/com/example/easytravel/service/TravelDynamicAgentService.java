package com.example.easytravel.service;

import reactor.core.publisher.Flux;

public interface TravelDynamicAgentService {
    Flux<String> runDynamicAgent(String chatId, String userQuery);

}
