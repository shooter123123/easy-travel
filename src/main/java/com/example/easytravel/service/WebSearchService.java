package com.example.easytravel.service;

import com.example.easytravel.dto.ChatResponseDTO;
import reactor.core.publisher.Flux;

public interface WebSearchService {
    /** 流式返回模型回复（纯文本即可；如果你已有 ChatResponseDTO 也可以替换返回类型） */
    Flux<ChatResponseDTO> chat(String chatId,String prompt);
}
