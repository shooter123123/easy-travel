package com.example.easytravel.controller;

import com.example.easytravel.service.TravelDynamicAgentService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/travel")
@RequiredArgsConstructor
public class TravelDynamicAgentController {

    private final TravelDynamicAgentService dynamicAgentService;

    /**
     * SSE 流式智能体输出
     * - Content-Type: text/event-stream
     * - 每个 String 作为一个 SSE 事件的 data 发送给前端
     */
    @PostMapping(
            value = "/agent/dynamic",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE
    )
    public Flux<String> runDynamic(
            HttpServletResponse response,
            @RequestHeader(value = "chatId", required = false) String chatId,
            @RequestBody String userQuery
    ) {
        // 设置响应头，确保 SSE 正常工作
        response.setCharacterEncoding("UTF-8");
        response.setHeader("X-Accel-Buffering", "no");
        
        if (!StringUtils.hasText(userQuery)) {
            // 这里直接返回一个只包含错误信息的 Flux
            return Flux.just("Goal must not be blank.");
        }

        // 核心：调用智能体（返回 Flux<String>）
        return dynamicAgentService.runDynamicAgent(chatId, userQuery);
    }
}
