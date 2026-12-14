package com.funk.hrmanagement.module.interview.deepseek;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.exception.BusinessException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Slf4j
@Component
@RequiredArgsConstructor
public class DeepSeekClient {

    private final DeepSeekProperties properties;
    private final ObjectMapper objectMapper;
    private volatile HttpClient sharedClient;

    public String chat(List<ChatMessage> messages) {
        ensureConfigured();
        Map<String, Object> body = buildBody(messages, false, null);
        try {
            HttpResponse<String> response = send(body, false);
            if (response.statusCode() >= 400) {
                log.error("DeepSeek 对话错误 status={} body={}", response.statusCode(), response.body());
                throw new BusinessException("AI 服务繁忙，请稍后重试");
            }
            String raw = response.body();
            if (!StringUtils.hasText(raw)) {
                throw new BusinessException("AI 返回为空");
            }
            JsonNode root = objectMapper.readTree(raw);
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (!content.isTextual() || content.asText().isBlank()) {
                throw new BusinessException("AI 返回内容为空");
            }
            return content.asText();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("DeepSeek 对话失败", e);
            throw new BusinessException("AI 服务繁忙，请稍后重试");
        }
    }

    public void streamChat(List<ChatMessage> messages, Consumer<String> onChunk) {
        streamChat(messages, onChunk, null);
    }

    public void streamChat(List<ChatMessage> messages, Consumer<String> onChunk, Double temperature) {
        ensureConfigured();
        Map<String, Object> body = buildBody(messages, true, temperature);
        try {
            HttpResponse<InputStream> response = sendStream(body);
            if (response.statusCode() >= 400) {
                String err;
                try (InputStream in = response.body()) {
                    err = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
                log.error("DeepSeek 流式错误 status={} body={}", response.statusCode(), err);
                throw new BusinessException("AI 服务繁忙，请稍后重试");
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    handleSseLine(line, onChunk);
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("DeepSeek 流式失败", e);
            throw new BusinessException("AI 服务繁忙，请稍后重试");
        }
    }

    private Map<String, Object> buildBody(List<ChatMessage> messages, boolean stream, Double temperature) {
        if (messages == null || messages.isEmpty()) {
            throw new BusinessException("消息不能为空");
        }
        List<Map<String, String>> msgList = new ArrayList<>();
        for (ChatMessage m : messages) {
            Map<String, String> item = new HashMap<>();
            item.put("role", m.getRole() == null ? "user" : m.getRole());
            item.put("content", m.getContent() == null ? "" : m.getContent());
            msgList.add(item);
        }
        Map<String, Object> body = new HashMap<>();
        body.put("model", properties.getModel());
        body.put("stream", stream);
        body.put("messages", msgList);
        if (temperature != null) {
            body.put("temperature", temperature);
        }
        return body;
    }

    private HttpResponse<String> send(Map<String, Object> body, boolean stream) throws Exception {
        String json = objectMapper.writeValueAsString(body);
        HttpRequest request = baseRequest(json, stream).build();
        return httpClient().send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private HttpResponse<InputStream> sendStream(Map<String, Object> body) throws Exception {
        String json = objectMapper.writeValueAsString(body);
        HttpRequest request = baseRequest(json, true).build();
        return httpClient().send(request, HttpResponse.BodyHandlers.ofInputStream());
    }

    private HttpRequest.Builder baseRequest(String json, boolean stream) {
        String base = properties.getBaseUrl();
        if (base != null && base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String accept = stream ? "text/event-stream" : "application/json";
        return HttpRequest.newBuilder()
                .uri(URI.create(base + "/chat/completions"))
                .timeout(Duration.ofSeconds(Math.max(30, properties.getReadTimeoutSeconds())))
                .header("Authorization", "Bearer " + properties.getApiKey())
                .header("Content-Type", "application/json")
                .header("Accept", accept)
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
    }

    private HttpClient httpClient() {
        HttpClient existing = sharedClient;
        if (existing != null) {
            return existing;
        }
        synchronized (this) {
            if (sharedClient == null) {
                sharedClient = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(Math.max(1, properties.getConnectTimeoutSeconds())))
                        .build();
            }
            return sharedClient;
        }
    }

    private void handleSseLine(String line, Consumer<String> onChunk) {
        if (!StringUtils.hasText(line)) {
            return;
        }
        String payload = line.trim();
        if (payload.startsWith("data:")) {
            payload = payload.substring(5).trim();
        }
        if (!StringUtils.hasText(payload) || "[DONE]".equals(payload)) {
            return;
        }
        try {
            JsonNode root = objectMapper.readTree(payload);
            JsonNode content = root.path("choices").path(0).path("delta").path("content");
            if (content.isTextual() && !content.asText().isEmpty()) {
                onChunk.accept(content.asText());
            }
        } catch (Exception e) {
            log.debug("跳过非 JSON 的 SSE 行: {}", payload);
        }
    }

    private void ensureConfigured() {
        if (!StringUtils.hasText(properties.getApiKey())) {
            throw new BusinessException("AI 服务未配置");
        }
    }
}
