package com.example.easytravel.tools;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class ToolsInit {

    private final QWeatherNowTool qWeatherNowTool;

    public ToolsInit(QWeatherNowTool qWeatherNowTool) {
        this.qWeatherNowTool = qWeatherNowTool;
    }

    /** 现在仅提供“实况天气”这一种工具 */
    public List<ToolCallback> getTools() {
        return List.of(buildQWeatherNowTool());
    }

    private ToolCallback buildQWeatherNowTool() {
        return FunctionToolCallback.builder(
                        "QWeatherNowService",
                        qWeatherNowTool
                )
                .description("查询和风天气实况（/v7/weather/now）。示例: {\"location\":\"杭州\"} 或 {\"location\":\"116.41,39.92\"}")
                .inputType(QWeatherNowTool.Request.class)
                .toolMetadata(ToolMetadata.builder().returnDirect(false).build()) // 让模型二次总结
                .build();
    }
}
