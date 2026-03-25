package com.example.easytravel.modulerag.retriever;

import com.example.easytravel.dto.TavilySearchResponse;
import com.example.easytravel.modulerag.core.TavilySearchEngine;
import com.example.easytravel.modulerag.data.TavilyDataClean;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.lang.Nullable;

import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;

/**
 * WebSearchRetriever (Tavily + TavilyDataClean)
 * - TavilySearchEngine 执行 /search
 * - TavilyDataClean 负责结果清洗为 Spring AI Document
 * - 支持最大条数限制
 */
public class WebSearchRetriever implements DocumentRetriever {

    private static final Logger log = LoggerFactory.getLogger(WebSearchRetriever.class);

    private final TavilySearchEngine searchEngine;
    private final TavilyDataClean dataClean;
    private final int maxResults;

    private WebSearchRetriever(Builder b) {
        this.searchEngine = Objects.requireNonNull(b.searchEngine, "searchEngine must not be null");
        this.dataClean   = Objects.requireNonNull(b.dataClean,   "dataClean must not be null");
        this.maxResults  = b.maxResults <= 0 ? 8 : b.maxResults;
    }

    public static Builder builder() {
        return new Builder();
    }

    @NotNull
    @Override
    public List<Document> retrieve(@Nullable Query query) {
        final String q = query == null ? null : query.text();
        if (q == null || q.isBlank()) {
            log.warn("WebSearchRetriever#retrieve | empty query, return empty list");
            return List.of();
        }

        // 调用引擎（可在此覆盖部分默认参数）
        TavilySearchResponse resp = searchEngine.search(q);

        try {
            // 清洗 + 截断
            List<Document> docs = dataClean.getData(resp);
            docs = dataClean.limitResults(docs, this.maxResults);

            log.debug("WebSearchRetriever#retrieve | size={}, query='{}'", docs.size(), q);
            return docs;
        } catch (URISyntaxException e) {
            throw new RuntimeException("URL parse error during data clean: " + e.getMessage(), e);
        }
    }

    /** 透传链接索引：1-based 序号 -> URL */
    public java.util.Map<Integer, String> getWebLink() {
        return dataClean.getWebLink();
    }

    /* ================================ Builder ================================ */

    public static final class Builder {
        private TavilySearchEngine searchEngine;
        private TavilyDataClean dataClean;
        private int maxResults = 8;

        public Builder searchEngine(TavilySearchEngine engine) {
            this.searchEngine = engine; return this;
        }
        public Builder dataClean(TavilyDataClean cleaner) {
            this.dataClean = cleaner; return this;
        }
        public Builder maxResults(int maxResults) {
            this.maxResults = maxResults; return this;
        }
        public WebSearchRetriever build() {
            return new WebSearchRetriever(this);
        }
    }
}
