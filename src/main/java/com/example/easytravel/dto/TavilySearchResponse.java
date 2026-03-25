package com.example.easytravel.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Tavily /search 响应体（record + 内部 record）
 * 参考官方文档的 Response 模型与示例 JSON。
 * - query: 执行的查询
 * - answer: 若请求了 include_answer（true/basic/advanced）才会出现
 * - images: 若请求了 include_images，数组项在 include_image_descriptions=true 时含 {url, description}
 * - results: 排序后的检索结果，含 title/url/content/score/raw_content/favicon 等
 * - auto_parameters: 当启用 auto_parameters 才会出现，如 { topic, search_depth }
 * - response_time: 本次请求耗时（秒）
 * - request_id: 请求 ID
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TavilySearchResponse(
        @JsonProperty("query") String query,

        @JsonProperty("answer") String answer,

        /** 文档说明：当 include_image_descriptions=true 时，子项含 {url, description} */
        @JsonProperty("images") List<ImageItem> images,

        /** 检索结果数组（按相关性排序） */
        @JsonProperty("results") List<ResultItem> results,

        /** 自动调参返回，仅当 auto_parameters=true 时出现 */
        @JsonProperty("auto_parameters") AutoParameters autoParameters,

        /** 本次请求耗时（秒） */
        @JsonProperty("response_time") Double responseTime,

        /** 请求 ID */
        @JsonProperty("request_id") String requestId
) {
    /**
     * results[*]
     * 官方示例包含字段：title, url, content, score, raw_content, favicon
     * 若后续文档扩展（如 published_date/author 等），可在此追加可空字段。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ResultItem(
            @JsonProperty("title") String title,
            @JsonProperty("url") String url,
            @JsonProperty("content") String content,
            @JsonProperty("score") Double score,
            @JsonProperty("raw_content") String rawContent,
            @JsonProperty("favicon") String favicon
    ) {}

    /**
     * images[*]
     * include_images=true 时返回；当 include_image_descriptions=true，包含描述字段。
     * 文档说明“List of query-related images… each item will have url and description”（可空处理）。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ImageItem(
            @JsonProperty("url") String url,
            @JsonProperty("description") String description
    ) {}

    /**
     * auto_parameters
     * 当 auto_parameters=true 时，返回实际采用的参数（如 topic / search_depth）。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AutoParameters(
            @JsonProperty("topic") String topic,
            @JsonProperty("search_depth") String searchDepth
    ) {}
}
