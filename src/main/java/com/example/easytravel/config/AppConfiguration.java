package com.example.easytravel.config;

import com.alibaba.cloud.ai.memory.jdbc.SQLiteChatMemoryRepository;
import com.example.easytravel.advisor.ReReadingAdvisor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

@Configuration
public class AppConfiguration {

	// ========== 1) SQLite 专用 DataSource / JdbcTemplate（供“对话记忆”使用） ==========
	@Bean("sqliteDataSource")
	public DataSource sqliteDataSource(
			@Value("${spring.datasource.url}") String url,
			@Value("${spring.datasource.username:}") String user,
			@Value("${spring.datasource.password:}") String pass,
			@Value("${spring.datasource.driver-class-name}") String driver) {
		return DataSourceBuilder.create()
				.url(url)
				.username(user)
				.password(pass)
				.driverClassName(driver)
				.build();
	}

	@Bean("sqliteJdbcTemplate")
	public JdbcTemplate sqliteJdbcTemplate(@Qualifier("sqliteDataSource") DataSource ds) {
		return new JdbcTemplate(ds);
	}

	/** 记忆仓库明确走 SQLite，避免去连 PostgreSQL */
	@Bean("messageWindowChatMemory")
	public ChatMemory messageWindowChatMemory(@Qualifier("sqliteJdbcTemplate") JdbcTemplate sqliteJdbcTemplate) {
		return MessageWindowChatMemory.builder()
				.chatMemoryRepository(
						SQLiteChatMemoryRepository.sqliteBuilder()
								.jdbcTemplate(sqliteJdbcTemplate) // ★ 只走 SQLite
								.build()
				)
				.maxMessages(30) // 需要可调就抽到配置
				.build();
	}

	// ========== 2) 顾问/工具等全局 Bean ==========
	@Bean
	public SimpleLoggerAdvisor simpleLoggerAdvisor() {
		return new SimpleLoggerAdvisor(100);
	}

	@Bean
	public ReReadingAdvisor reReadingAdvisor() {
		return new ReReadingAdvisor().withOrder(0);
	}

	@Bean
	public MessageChatMemoryAdvisor messageChatMemoryAdvisor(
			@Qualifier("messageWindowChatMemory") ChatMemory chatMemory) {
		return MessageChatMemoryAdvisor.builder(chatMemory).order(1).build();
	}

	@Bean
	public ToolCallingManager toolCallingManager() {
		return ToolCallingManager.builder().build();
	}

	// ========== 3) 查询重写 Prompt & 零温度 ChatClient ==========
	@Bean("rewritePromptTemplate")
	public PromptTemplate rewritePromptTemplate() {
		return new PromptTemplate("""
        You are a "retrieval query rewriter". Based on the **current user input** and the **brief conversation history**, generate 1–3 rewritten queries that are more searchable, information-complete, and concise.

        Rules:
        - Preserve the original language and context
        - Do not drop key information (entities, places, time, constraints, quantities, units)
        - Remove pleasantries and irrelevant content
        - Do not fabricate any new facts
        - Prefer keywords/phrases over long sentences; keep numeric ranges when necessary

        Conversation history (last {history_turns} turns):
        {history}

        Current user input:
        {query}

        Rewritten queries:
        """);
	}


	/** 查询重写专用 ChatClient：零温度、无顾问 */
	@Bean("rewriteChatClient")
	public ChatClient rewriteChatClient(@Qualifier("dashscopeChatModel") ChatModel chatModel) {
		var zeroTempOptions = com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions.builder()
				.withTemperature(0.0)
				.withTopP(1.0)
				.build();
		return ChatClient.builder(chatModel).defaultOptions(zeroTempOptions).build();
	}
}
