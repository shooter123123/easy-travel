package com.example.easytravel.config;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "tavily")
public class TavilySearchProperties {

    /** 非 Body，但必须：基地址与鉴权 */
    @NotBlank
    private String baseUrl = "https://api.tavily.com"; // 官方基址
    @NotBlank
    private String apiKey;

    /** 1) 自动调参（可能把 depth 升为 advanced → 2 credits） */
    private Boolean autoParameters = false;

    /** 2) 主题 */
    private Topic topic = Topic.general; // general|news|finance

    /** 3) 深度（basic=1 credit, advanced=2 credits） */
    private SearchDepth searchDepth = SearchDepth.basic;

    /** 4) 每源内容块数（仅 advanced 有效，1..3） */
    @Min(1) @Max(3)
    private Integer chunksPerSource = 3;

    /** 5) 结果条数（0..20） */
    @Min(0) @Max(20)
    private Integer maxResults = 5;

    /** 6) 时间过滤（快捷枚举） */
    private TimeRange timeRange; // day|week|month|year|d|w|m|y

    /** 7) 时间过滤（绝对日期） */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate; // YYYY-MM-DD
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;   // YYYY-MM-DD

    /** 8) 是否返回答案：false / basic / advanced / true(=basic) */
    @Pattern(regexp = "(?i)false|true|basic|advanced")
    private String includeAnswer = "false";

    /** 9) 返回原始内容：false / true|markdown|text */
    @Pattern(regexp = "(?i)false|true|markdown|text")
    private String includeRawContent = "false";

    /** 10) 图片相关 */
    private Boolean includeImages = false;
    private Boolean includeImageDescriptions = false;

    /** 11) 其它开关 */
    private Boolean includeFavicon = false;

    /** 12) 域名过滤 */
    private List<@NotBlank String> includeDomains; // ≤300
    private List<@NotBlank String> excludeDomains; // ≤150

    /** 13) 国家（仅 topic=general 有效），保持字符串以便与官方枚举对齐 */
    private String country; // e.g., "china", "united states"

    public enum Topic { general, news, finance }
    public enum SearchDepth { basic, advanced }
    public enum TimeRange { day, week, month, year, d, w, m, y }
}
