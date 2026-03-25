package com.example.easytravel.tools;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.zip.GZIPInputStream;

/**
 * 和风天气（专属 API Host）工具：
 * 1) 通过 /geo/v2/city/lookup 解析任意地点为 LocationID
 * 2) 通过 /v7/weather/now 获取实况天气
 * - Host: pf6tupk9gw.re.qweatherapi.com
 * - Auth: 请求头 X-QW-Api-Key（不要 header+query 混用）
 * - URI 模板变量自动进行 UTF-8 编码（支持“北京”等中文）
 * - 兼容 gzip 响应：按 byte[] 获取 -> 判断/解压 -> 再 JSON 解析
 */
@Slf4j
@Component
public class QWeatherNowTool implements Function<QWeatherNowTool.Request, QWeatherNowTool.Response> {

    private final RestClient rest;
    private final ObjectMapper om;

    /** 专属 API Host（提供默认值，可被 application.yml 覆盖） */
    @Value("${easytravel.tools.qweather.host:pf6tupk9gw.re.qweatherapi.com}")
    private String apiHost;

    /** API Key（建议通过环境变量注入） */
    @Value("${easytravel.tools.qweather.key}")
    private String apiKey;

    public QWeatherNowTool(RestClient.Builder builder) {
        this.rest = builder.build();
        this.om = new ObjectMapper();
    }

    @Override
    public Response apply(Request req) {
        try {
            final String location = opt(req.getLocation());
            final String lang     = dft(req.getLang(), "zh");
            final String unit     = dft(req.getUnit(), "m"); // m=公制, i=英制

            if (!StringUtils.hasText(apiHost) || !StringUtils.hasText(apiKey)) {
                return Response.error("QWeather host 或 key 未配置");
            }
            if (!StringUtils.hasText(location)) {
                return Response.error("location 不能为空");
            }

            // 1) 解析为 LocationID（支持中文/经纬度/已有ID）
            final String locationId = resolveLocationId(location, lang);
            if (!StringUtils.hasText(locationId)) {
                return Response.error("未找到匹配的地点：" + location);
            }

            // 2) 实况天气 /v7/weather/now
            Map<String, Object> body = getJson(
                    "https://{host}/v7/weather/now?location={loc}&lang={lang}&unit={unit}",
                    apiHost, locationId, lang, unit
            );
            if (!ok(body)) {
                return Response.error("实况失败，code=" + code(body) + ", raw=" + trimRaw(body));
            }

            Map<String, Object> now = castMap(body.get("now"));
            if (now == null || now.isEmpty()) {
                return Response.error("实况数据为空");
            }

            Now n = new Now();
            n.setObsTime(s(now.get("obsTime")));
            n.setTemp(s(now.get("temp")));
            n.setFeelsLike(s(now.get("feelsLike")));
            n.setText(s(now.get("text")));
            n.setWindDir(s(now.get("windDir")));
            n.setWindScale(s(now.get("windScale")));
            n.setWindSpeed(s(now.get("windSpeed")));
            n.setHumidity(s(now.get("humidity")));
            n.setPrecip(s(now.get("precip")));
            n.setPressure(s(now.get("pressure")));
            n.setVis(s(now.get("vis")));
            n.setCloud(s(now.get("cloud")));
            n.setDew(s(now.get("dew")));

            Response r = Response.ok();
            r.setType("now");
            r.setNow(n);
            return r;

        } catch (HttpClientErrorException e) { // 4xx/5xx
            return Response.error("HTTP " + e.getStatusCode().value() + " - " + e.getStatusText());
        } catch (HttpMessageConversionException e) {
            return Response.error("响应解析失败: " + e.getMessage());
        } catch (Exception e) {
            return Response.error("请求异常: " + e.getMessage());
        }
    }

    /** City Lookup：把中文/经纬度/名称统一解析成 LocationID */
    private String resolveLocationId(String input, String lang) {
        // 已是纯数字 ID：直接使用
        if (input.matches("\\d{6,}")) return input;

        Map<String, Object> geo = getJson(
                "https://{host}/geo/v2/city/lookup?location={q}&lang={lang}&number=1",
                apiHost, input, lang
        );

        if (!ok(geo)) {
            log.warn("city-lookup fail: code={}, raw={}", code(geo), trimRaw(geo));
            return null;
        }

        List<Map<String, Object>> locations = castListOfMap(geo.get("location"));
        if (locations == null || locations.isEmpty()) return null;

        Object id = locations.get(0).get("id");
        return id == null ? null : String.valueOf(id);
    }

    /** 发请求 → 按 byte[] 取回 → 若 gzip 则解压 → 按 JSON 解析成 Map，并保留 _raw 供排查 */
    private Map<String, Object> getJson(String urlTemplate, Object... uriVars) {
        ResponseEntity<byte[]> entity = rest.get()
                .uri(urlTemplate, uriVars)                  // 模板变量自动 UTF-8 编码中文
                .header("X-QW-Api-Key", apiKey)             // 认证仅用 Header（不要 header+query 混用）
                .retrieve()
                .toEntity(byte[].class);                    // 以字节接收（兼容 gzip）

        byte[] bytes = entity.getBody();
        if (bytes == null) bytes = new byte[0];

        String ce = entity.getHeaders().getFirst("Content-Encoding");
        if ("gzip".equalsIgnoreCase(ce) || isGzip(bytes)) {
            bytes = gunzip(bytes);
        }

        String raw = new String(bytes, StandardCharsets.UTF_8);
        try {
            Map<String, Object> map = om.readValue(raw, new TypeReference<>() {});
            map.put("_raw", raw.length() > 512 ? raw.substring(0, 512) + "..." : raw);
            return map;
        } catch (Exception parseErr) {
            Map<String, Object> m = new HashMap<>();
            m.put("code", "parse_error");
            m.put("_raw", raw.length() > 512 ? raw.substring(0, 512) + "..." : raw);
            m.put("_error", parseErr.getClass().getSimpleName() + ": " + parseErr.getMessage());
            return m;
        }
    }

    // ======= 辅助方法 =======
    private static boolean ok(Map<String, Object> body) {
        return body != null && Objects.equals(String.valueOf(body.get("code")), "200");
    }
    private static String code(Map<String, Object> body) { return body == null ? "null" : String.valueOf(body.get("code")); }
    private static String s(Object o) { return o == null ? "" : String.valueOf(o); }
    private static String dft(String v, String d) { return StringUtils.hasText(v) ? v.trim() : d; }
    private static String opt(String v) { return v == null ? "" : v.trim(); }
    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object o) { return (o instanceof Map) ? (Map<String, Object>) o : null; }
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> castListOfMap(Object o) { return (o instanceof List) ? (List<Map<String, Object>>) o : null; }
    private static String trimRaw(Map<String, Object> m) { Object r = m.get("_raw"); return r == null ? "" : r.toString(); }

    // gzip 判定：魔数 0x1F 0x8B
    private static boolean isGzip(byte[] b) {
        return b != null && b.length > 2 && (b[0] == (byte) 0x1f && b[1] == (byte) 0x8b);
    }
    // 解压 gzip
    private static byte[] gunzip(byte[] gz) {
        try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(gz));
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = gis.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        } catch (Exception e) {
            return gz; // 解压失败则原样返回，至少能看到原始内容
        }
    }

    // ===== DTO =====
    @Data
    public static class Request {
        /** 城市/区县名、经纬度 "lon,lat"、或 LocationID */
        private String location;
        /** 语言（默认 zh） */
        private String lang;
        /** 单位：m=公制(默认), i=英制 */
        private String unit;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Response {
        private boolean ok;
        private String error;
        private String type; // "now"
        private Now now;
        public static Response ok() { Response r = new Response(); r.ok = true; return r; }
        public static Response error(String msg) { Response r = new Response(); r.ok = false; r.error = msg; return r; }
    }

    @Data
    public static class Now {
        private String obsTime, text, temp, feelsLike, humidity;
        private String windDir, windScale, windSpeed;
        private String precip, pressure, vis, cloud, dew;
    }
}
