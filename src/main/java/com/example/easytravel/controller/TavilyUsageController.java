// TavilyUsageController.java
package com.example.easytravel.controller;

import com.example.easytravel.dto.TavilyUsageResponse;
import com.example.easytravel.service.TavilyUsageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class TavilyUsageController {
    /**
     * 获取 Tavily 查询次数
     */

    private final TavilyUsageService usageService;

    @GetMapping("/tavily/usage")
    public TavilyUsageResponse usage() {
        return usageService.getUsage();
    }
}
