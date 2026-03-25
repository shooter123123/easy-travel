package com.example.easytravel.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.List;

/**
 * Tavily /search 请求体（record + 手写 Builder）
 * - 字段命名严格对齐官方 API 的 snake_case
 * - include_answer 与 include_raw_content 为“布尔或字符串枚举”的联合类型
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TavilySearchRequest(
        // required
        @JsonProperty("query") String query,

        @JsonProperty("auto_parameters") Boolean autoParameters,

        @JsonProperty("topic") Topic topic,                       // general|news|finance
        @JsonProperty("search_depth") SearchDepth searchDepth,    // basic|advanced

        @JsonProperty("chunks_per_source") Integer chunksPerSource, // 1..3 (仅 advanced 生效)
        @JsonProperty("max_results") Integer maxResults,            // 0..20 (默认 5)

        @JsonProperty("time_range") TimeRange timeRange,            // day/week/month/year 或 d/w/m/y
        @JsonProperty("start_date") String startDate,               // YYYY-MM-DD
        @JsonProperty("end_date") String endDate,                   // YYYY-MM-DD

        @JsonProperty("include_answer") IncludeAnswer includeAnswer,           // false|true|basic|advanced
        @JsonProperty("include_raw_content") IncludeRawContent includeRawContent, // false|true|markdown|text

        @JsonProperty("include_images") Boolean includeImages,
        @JsonProperty("include_image_descriptions") Boolean includeImageDescriptions,
        @JsonProperty("include_favicon") Boolean includeFavicon,

        @JsonProperty("include_domains") List<String> includeDomains,
        @JsonProperty("exclude_domains") List<String> excludeDomains,

        @JsonProperty("country") String country                    // 仅 topic=general 有效
) {
    /** Builder 入口 */
    public static Builder builder() {
        return new Builder();
    }

    /** 手写 Builder*/
    public static class Builder {
        private String query;
        private Boolean autoParameters;

        private Topic topic;
        private SearchDepth searchDepth;

        private Integer chunksPerSource;
        private Integer maxResults;

        private TimeRange timeRange;
        private String startDate;
        private String endDate;

        private IncludeAnswer includeAnswer;
        private IncludeRawContent includeRawContent;

        private Boolean includeImages;
        private Boolean includeImageDescriptions;
        private Boolean includeFavicon;

        private List<String> includeDomains;
        private List<String> excludeDomains;

        private String country;

        public Builder query(String query) { this.query = query; return this; }
        public Builder autoParameters(Boolean autoParameters) { this.autoParameters = autoParameters; return this; }

        public Builder topic(Topic topic) { this.topic = topic; return this; }
        public Builder searchDepth(SearchDepth searchDepth) { this.searchDepth = searchDepth; return this; }

        public Builder chunksPerSource(Integer chunksPerSource) { this.chunksPerSource = chunksPerSource; return this; }
        public Builder maxResults(Integer maxResults) { this.maxResults = maxResults; return this; }

        public Builder timeRange(TimeRange timeRange) { this.timeRange = timeRange; return this; }
        public Builder startDate(String startDate) { this.startDate = startDate; return this; }
        public Builder endDate(String endDate) { this.endDate = endDate; return this; }

        /** include_answer: false/true/basic/advanced */
        public Builder includeAnswer(IncludeAnswer includeAnswer) { this.includeAnswer = includeAnswer; return this; }
        public Builder includeAnswer(boolean bool) { this.includeAnswer = IncludeAnswer.of(bool); return this; }
        public Builder includeAnswer(String mode) { this.includeAnswer = IncludeAnswer.of(mode); return this; }

        /** include_raw_content: false/true/markdown/text */
        public Builder includeRawContent(IncludeRawContent includeRawContent) { this.includeRawContent = includeRawContent; return this; }
        public Builder includeRawContent(boolean bool) { this.includeRawContent = IncludeRawContent.of(bool); return this; }
        public Builder includeRawContent(String mode) { this.includeRawContent = IncludeRawContent.of(mode); return this; }

        public Builder includeImages(Boolean includeImages) { this.includeImages = includeImages; return this; }
        public Builder includeImageDescriptions(Boolean includeImageDescriptions) { this.includeImageDescriptions = includeImageDescriptions; return this; }
        public Builder includeFavicon(Boolean includeFavicon) { this.includeFavicon = includeFavicon; return this; }

        public Builder includeDomains(List<String> includeDomains) { this.includeDomains = includeDomains; return this; }
        public Builder excludeDomains(List<String> excludeDomains) { this.excludeDomains = excludeDomains; return this; }

        public Builder country(String country) { this.country = country; return this; }

        public TavilySearchRequest build() {
            return new TavilySearchRequest(
                    query,
                    autoParameters,
                    topic, searchDepth,
                    chunksPerSource, maxResults,
                    timeRange, startDate, endDate,
                    includeAnswer, includeRawContent,
                    includeImages, includeImageDescriptions, includeFavicon,
                    includeDomains, excludeDomains,
                    country
            );
        }
    }

    /** topic 枚举 */
    public enum Topic {
        general, news, finance
    }

    /** search_depth 枚举 */
    public enum SearchDepth {
        basic, advanced
    }

    /**
     * time_range：允许 day/week/month/year 以及 d/w/m/y
     * - 如果你只想输出全称，可在 Service 层做归一化
     */
    public enum TimeRange {
        day, week, month, year, d, w, m, y;

        @JsonValue
        public String toJson() {
            return name();
        }
    }

    /**
     * include_answer 联合类型：boolean 或 "basic"/"advanced"
     * - Jackson 通过 @JsonCreator 接受 boolean 或字符串
     */
    public static final class IncludeAnswer {
        private final Boolean boolValue;
        private final String strValue; // "basic" or "advanced"

        private IncludeAnswer(Boolean b, String s) { this.boolValue = b; this.strValue = s; }

        public static IncludeAnswer of(boolean b) { return new IncludeAnswer(b, null); }
        public static IncludeAnswer of(String s)  { return new IncludeAnswer(null, s); }

        @JsonCreator
        public static IncludeAnswer from(Object any) {
            if (any instanceof Boolean b) return of(b);
            return of(String.valueOf(any));
        }

        @JsonValue
        public Object toJson() {
            return boolValue != null ? boolValue : strValue;
        }

        public boolean isBoolean() { return boolValue != null; }
        public Boolean booleanValue() { return boolValue; }
        public String stringValue() { return strValue; }
    }

    /**
     * include_raw_content 联合类型：boolean 或 "markdown"/"text"
     */
    public static final class IncludeRawContent {
        private final Boolean boolValue;
        private final String strValue; // "markdown" or "text"

        private IncludeRawContent(Boolean b, String s) { this.boolValue = b; this.strValue = s; }

        public static IncludeRawContent of(boolean b) { return new IncludeRawContent(b, null); }
        public static IncludeRawContent of(String s)  { return new IncludeRawContent(null, s); }

        @JsonCreator
        public static IncludeRawContent from(Object any) {
            if (any instanceof Boolean b) return of(b);
            return of(String.valueOf(any));
        }

        @JsonValue
        public Object toJson() {
            return boolValue != null ? boolValue : strValue;
        }

        public boolean isBoolean() { return boolValue != null; }
        public Boolean booleanValue() { return boolValue; }
        public String stringValue() { return strValue; }
    }
}
