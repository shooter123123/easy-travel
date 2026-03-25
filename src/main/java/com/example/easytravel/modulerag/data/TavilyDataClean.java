package com.example.easytravel.modulerag.data;

import com.example.easytravel.dto.TavilySearchResponse;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Data Cleansing for Tavily: Filters/normalizes results and converts them into Spring AI Document objects.
 */
@Component
public class TavilyDataClean {

    /** 结果文本的最小长度（过短的跳过） */
    private static final int MIN_TEXT_LEN = 10;

    private static final Pattern URL_PATTERN = Pattern.compile("https?://\\S+");

    /** 对外暴露：序号 -> 链接 的映射（与阿里示例保持一致） */
    private static final Map<Integer, String> WebLink_MAP = new HashMap<>();

    /**
     * 将 Tavily 响应清洗为 RAG 可用的 Spring AI Documents
     */
    public List<Document> getData(TavilySearchResponse resp) throws URISyntaxException {
        List<Document> documents = new ArrayList<>();
        WebLink_MAP.clear(); // 本轮重置

        if (resp == null || resp.results() == null || resp.results().isEmpty()) {
            return documents;
        }

        // 顶层公共元数据
        Map<String, Object> baseMeta = getQueryMetadata(resp);

        for (int i = 0; i < resp.results().size(); i++) {
            TavilySearchResponse.ResultItem item = resp.results().get(i);
            if (item == null) continue;

            // 1. 选择文本：raw_content 优先 -> content
            String rawText = prefer(item.rawContent(), item.content(), null);

            // 2. 清洗文本：移除 URL
            String text = cleanText(rawText);

            // 3. 校验长度
            if (!StringUtils.hasText(text) || text.length() < MIN_TEXT_LEN) {
                // 跳过过短或空文本
                continue;
            }

            // 组装页面级元数据
            Map<String, Object> pageMeta = new LinkedHashMap<>(baseMeta);
            pageMeta.putAll(getResultItemMetadata(item));

            // 写入链接映射（1-based）
            if (StringUtils.hasText(item.url())) {
                WebLink_MAP.put(i + 1, item.url());
            }

            // 构造 Document
            Document document = Document.builder()
                    .text(text) // 使用清洗后的不含URL的文本
                    .metadata(pageMeta)
                    .score(item.score())
                    .build();

            documents.add(document);
        }

        return documents;
    }

    /**
     * 访问上一轮的链接索引映射（1-based）
     */
    public Map<Integer, String> getWebLink() {
        return WebLink_MAP;
    }

    /**
     * 最多返回前 minResults 条
     */
    public List<Document> limitResults(List<Document> documents, int minResults) {
        int limit = Math.min(documents.size(), Math.max(0, minResults));
        return documents.subList(0, limit);
    }

    /* ========================= 内部工具 ========================= */

    /**
     * 核心清洗逻辑：移除文本中的 URL
     */
    private String cleanText(String content) {
        if (!StringUtils.hasText(content)) {
            return null;
        }
        // 将所有匹配到的 URL 替换为空字符串（或者替换为 " " 防止单词粘连）
        // 这里选择替换为空格，然后 trim
        String cleaned = URL_PATTERN.matcher(content).replaceAll(" ");
        // 移除多余的连续空格并去除首尾空格
        return cleaned.replaceAll("\\s+", " ").trim();
    }

    private Map<String, Object> getQueryMetadata(TavilySearchResponse resp) {
        Map<String, Object> meta = new LinkedHashMap<>();

        if (StringUtils.hasText(resp.query())) {
            meta.put("query", resp.query());
        }
        if (StringUtils.hasText(resp.requestId())) {
            meta.put("request_id", resp.requestId());
        }
        if (resp.responseTime() != null) {
            meta.put("response_time", resp.responseTime());
        }
        if (resp.autoParameters() != null) {
            if (StringUtils.hasText(resp.autoParameters().topic())) {
                meta.put("topic", resp.autoParameters().topic());
            }
            if (StringUtils.hasText(resp.autoParameters().searchDepth())) {
                meta.put("search_depth", resp.autoParameters().searchDepth());
            }
        }
        meta.put("source", "tavily");
        return meta;
    }

    private Map<String, Object> getResultItemMetadata(TavilySearchResponse.ResultItem item) throws URISyntaxException {
        Map<String, Object> md = new LinkedHashMap<>();
        if (item.title() != null) md.put("title", item.title());
        if (item.url() != null) {
            md.put("url", item.url());
            String host = tryGetHost(item.url());
            if (host != null) md.put("host", host);
        }
        if (item.favicon() != null) md.put("favicon", item.favicon());
        if (item.score() != null) md.put("score", item.score());
        return md;
    }

    private static String tryGetHost(String url) throws URISyntaxException {
        if (!StringUtils.hasText(url)) return null;
        try {
            return new URI(url).getHost();
        } catch (Exception e) {
            throw new URISyntaxException(url, "Invalid URL");
        }
    }

    private static String prefer(String a, String b, String fallback) {
        if (StringUtils.hasText(a)) return a;
        if (StringUtils.hasText(b)) return b;
        return fallback;
    }
}