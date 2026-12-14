package com.funk.hrmanagement.module.interview.livekit;

import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * LiveKit 访问令牌（JWT HS256）。
 * <p>
 * 开发模式默认密钥 {@code secret} 不足 256 bit，JJWT 0.12+ 会拒绝签发；
 * 这里用与 LiveKit 服务端一致的 HMAC-SHA256 直接签名，兼容短密钥。
 */
@Service
@RequiredArgsConstructor
public class LiveKitTokenService {

    private static final long TTL_SECONDS = 6 * 60 * 60;
    private static final Base64.Encoder B64URL = Base64.getUrlEncoder().withoutPadding();

    private final LiveKitProperties properties;
    private final ObjectMapper objectMapper;

    public boolean isConfigured() {
        return StringUtils.hasText(properties.getApiKey()) && StringUtils.hasText(properties.getApiSecret());
    }

    public String createAccessToken(String identity, String name, String roomName, boolean canPublish) {
        if (!isConfigured()) {
            throw new BusinessException("LiveKit 未配置");
        }
        try {
            Instant now = Instant.now();
            Map<String, Object> video = new LinkedHashMap<>();
            video.put("roomJoin", true);
            video.put("room", roomName);
            video.put("canPublish", canPublish);
            video.put("canSubscribe", true);
            video.put("canPublishData", canPublish);

            Map<String, Object> header = new LinkedHashMap<>();
            header.put("alg", "HS256");
            header.put("typ", "JWT");

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("iss", properties.getApiKey());
            payload.put("sub", identity);
            payload.put("name", name == null ? identity : name);
            payload.put("video", video);
            payload.put("nbf", now.minusSeconds(10).getEpochSecond());
            payload.put("iat", now.getEpochSecond());
            payload.put("exp", now.plusSeconds(TTL_SECONDS).getEpochSecond());

            String headerPart = B64URL.encodeToString(objectMapper.writeValueAsBytes(header));
            String payloadPart = B64URL.encodeToString(objectMapper.writeValueAsBytes(payload));
            String signingInput = headerPart + "." + payloadPart;

            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    properties.getApiSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String signature = B64URL.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.US_ASCII)));
            return signingInput + "." + signature;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("生成 LiveKit Token 失败: " + e.getMessage());
        }
    }

    public String getUrl() {
        return properties.getUrl();
    }
}
