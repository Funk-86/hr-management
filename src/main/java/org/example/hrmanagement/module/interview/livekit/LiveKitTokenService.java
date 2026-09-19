package org.example.hrmanagement.module.interview.livekit;

import io.jsonwebtoken.Jwts;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class LiveKitTokenService {

    private static final long TTL_SECONDS = 6 * 60 * 60;

    private final LiveKitProperties properties;

    public boolean isConfigured() {
        return StringUtils.hasText(properties.getApiKey()) && StringUtils.hasText(properties.getApiSecret());
    }

    public String createAccessToken(String identity, String name, String roomName, boolean canPublish) {
        if (!isConfigured()) {
            throw new BusinessException("LiveKit 未配置");
        }
        Instant now = Instant.now();
        Map<String, Object> video = new LinkedHashMap<>();
        video.put("roomJoin", true);
        video.put("room", roomName);
        video.put("canPublish", canPublish);
        video.put("canSubscribe", true);
        video.put("canPublishData", canPublish);

        SecretKey key = new SecretKeySpec(
                properties.getApiSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");

        return Jwts.builder()
                .issuer(properties.getApiKey())
                .subject(identity)
                .claim("name", name == null ? identity : name)
                .claim("video", video)
                .issuedAt(Date.from(now))
                .notBefore(Date.from(now.minusSeconds(10)))
                .expiration(Date.from(now.plusSeconds(TTL_SECONDS)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    public String getUrl() {
        return properties.getUrl();
    }
}
