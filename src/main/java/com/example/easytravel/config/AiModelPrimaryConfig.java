// src/main/java/com/example/easytravel/config/AiModelPrimaryConfig.java
package com.example.easytravel.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.ai.chat.model.ChatModel;

@Configuration
public class AiModelPrimaryConfig {

    @Bean
    @Primary
    public ChatModel primaryChatModel(@Qualifier("dashscopeChatModel") ChatModel dashscope) {
        return dashscope; // 让所有需要“单个 ChatModel”的地方都拿到 DashScope
    }
}
