package com.tomato.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.config.AppProperties;
import com.tomato.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Persistent profile avatar storage backed by Cloudinary signed HTTPS uploads.
 * Never writes images to ephemeral local disk and never stores base64 data in MongoDB.
 */
@Service
public class AvatarStorageService
{
    private static final Logger log = LoggerFactory.getLogger(AvatarStorageService.class);

    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public AvatarStorageService(AppProperties appProperties, ObjectMapper objectMapper)
    {
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
    }

    public boolean isConfigured()
    {
        return appProperties.getCloudinary().isConfigured();
    }

    public StoredAvatar uploadAvatar(Long userId, byte[] imageBytes, String contentType, String extension)
    {
        AppProperties.Cloudinary cfg = appProperties.getCloudinary();
        if (!cfg.isConfigured())
        {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Persistent avatar storage is not configured. Set CLOUDINARY_CLOUD_NAME, "
                            + "CLOUDINARY_API_KEY, and CLOUDINARY_API_SECRET on the backend."
            );
        }

        long timestamp = Instant.now().getEpochSecond();
        String folder = (cfg.getFolder() != null && !cfg.getFolder().isBlank())
                ? cfg.getFolder().trim()
                : "tomato_live/avatars";
        String publicId = "user_" + userId + "_" + UUID.randomUUID().toString().substring(0, 8);

        Map<String, String> paramsToSign = new TreeMap<>();
        paramsToSign.put("folder", folder);
        paramsToSign.put("public_id", publicId);
        paramsToSign.put("timestamp", String.valueOf(timestamp));
        String signature = signCloudinaryParams(paramsToSign, cfg.getApiSecret().trim());

        String safeFilename = publicId + "." + extension;
        ByteArrayResource fileResource = new ByteArrayResource(imageBytes)
        {
            @Override
            public String getFilename()
            {
                return safeFilename;
            }
        };

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", fileResource);
        body.add("api_key", cfg.getApiKey().trim());
        body.add("timestamp", String.valueOf(timestamp));
        body.add("folder", folder);
        body.add("public_id", publicId);
        body.add("signature", signature);

        String url = "https://api.cloudinary.com/v1_1/" + cfg.getCloudName().trim() + "/image/upload";
        try
        {
            String raw = buildClient(cfg.getTimeoutMs()).post()
                    .uri(url)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(raw);
            String secureUrl = root.path("secure_url").asText(null);
            String returnedPublicId = root.path("public_id").asText(null);
            if (secureUrl == null || secureUrl.isBlank())
            {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Image storage did not return a valid URL");
            }
            return new StoredAvatar(secureUrl, returnedPublicId);
        }
        catch (ApiException ex)
        {
            throw ex;
        }
        catch (Exception ex)
        {
            log.warn("Cloudinary avatar upload failed for user {}: {}", userId, ex.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY,
                    "Failed to upload profile picture to persistent storage");
        }
    }

    public void deleteAvatarQuietly(String publicId)
    {
        if (publicId == null || publicId.isBlank())
        {
            return;
        }
        AppProperties.Cloudinary cfg = appProperties.getCloudinary();
        if (!cfg.isConfigured())
        {
            return;
        }

        long timestamp = Instant.now().getEpochSecond();
        Map<String, String> paramsToSign = new TreeMap<>();
        paramsToSign.put("public_id", publicId);
        paramsToSign.put("timestamp", String.valueOf(timestamp));
        String signature = signCloudinaryParams(paramsToSign, cfg.getApiSecret().trim());

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("public_id", publicId);
        body.add("api_key", cfg.getApiKey().trim());
        body.add("timestamp", String.valueOf(timestamp));
        body.add("signature", signature);

        String url = "https://api.cloudinary.com/v1_1/" + cfg.getCloudName().trim() + "/image/destroy";
        try
        {
            buildClient(cfg.getTimeoutMs()).post()
                    .uri(url)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        }
        catch (Exception ex)
        {
            log.warn("Cloudinary avatar cleanup failed for {}: {}", publicId, ex.getClass().getSimpleName());
        }
    }

    private RestClient buildClient(int timeoutMs)
    {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        return RestClient.builder().requestFactory(factory).build();
    }

    private String signCloudinaryParams(Map<String, String> sortedParams, String apiSecret)
    {
        StringBuilder canonical = new StringBuilder();
        for (Map.Entry<String, String> entry : sortedParams.entrySet())
        {
            if (canonical.length() > 0)
            {
                canonical.append('&');
            }
            canonical.append(entry.getKey()).append('=').append(entry.getValue());
        }
        canonical.append(apiSecret);

        try
        {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            byte[] digest = sha1.digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        }
        catch (NoSuchAlgorithmException ex)
        {
            throw new IllegalStateException("SHA-1 algorithm unavailable", ex);
        }
    }

    public record StoredAvatar(String secureUrl, String publicId)
    {
    }
}
