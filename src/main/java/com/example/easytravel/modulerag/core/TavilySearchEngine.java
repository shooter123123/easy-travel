package com.example.easytravel.modulerag.core;

import com.example.easytravel.dto.TavilySearchRequest;
import com.example.easytravel.dto.TavilySearchResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;

@Component
public class TavilySearchEngine {

	private final RestClient restClient;
	private final String apiKey;

	public TavilySearchEngine(RestClient.Builder builder,
							  @Value("${tavily.api-key}") String apiKey,
							  @Value("${tavily.base-url:https://api.tavily.com}") String baseUrl) {
		Assert.hasText(apiKey, "tavily.api-key must not be empty");
		this.apiKey = apiKey;

		this.restClient = builder
				.baseUrl(baseUrl)
				.defaultHeaders(this::applyDefaultHeaders)
				.build();
	}

	private void applyDefaultHeaders(HttpHeaders h) {
		h.setContentType(MediaType.APPLICATION_JSON);
		h.setBearerAuth(apiKey); // Authorization: Bearer tvly-...
		h.set(HttpHeaders.USER_AGENT, userAgent());
	}

	private static String userAgent() {
		return String.format(
				"%s/%s; java/%s; os/%s; arch/%s",
				"easytravel", "1.0.0",
				System.getProperty("java.version"),
				System.getProperty("os.name"),
				System.getProperty("os.arch")
		);
	}

	/* ============================== 对外入口 ============================== */

	/** 便捷入口：仅提供 query（其余参数使用 Tavily 默认） */
	public TavilySearchResponse search(String query) {
		Assert.hasText(query, "query must not be blank");
		TavilySearchRequest req = TavilySearchRequest.builder()
				.query(query)
				.includeRawContent(true)
				.build();
		return doSearch(req);
	}

	/* ============================== 内部实现 ============================== */

	private TavilySearchResponse doSearch(TavilySearchRequest req) {
		return restClient.post()
				.uri("/search")
				.body(req)
				.retrieve()
				// 400
				.onStatus(s -> s.value() == 400, (request, response) -> {
					String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
					throw new RuntimeException("Tavily 400 Bad Request: " + body);
				})
				// 401
				.onStatus(s -> s.value() == 401, (request, response) -> {
					String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
					throw new RuntimeException("Tavily 401 Unauthorized: " + body);
				})
				// 429（速率限制）
				.onStatus(s -> s.value() == 429, (request, response) -> {
					String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
					throw new RuntimeException("Tavily 429 Too Many Requests: " + body);
				})
				// 432（套餐/额度限制）
				.onStatus(s -> s.value() == 432, (request, response) -> {
					String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
					throw new RuntimeException("Tavily 432 Plan Limit Exceeded: " + body);
				})
				// 其它 4xx/5xx 兜底
				.onStatus(HttpStatusCode::isError, (request, response) -> {
					String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
					throw new RuntimeException("HTTP " + response.getStatusCode() + ": " + body);
				})
				.body(TavilySearchResponse.class);
	}
}
