package de.acme.speclab.audit.application;

import de.acme.speclab.audit.domain.ActorKind;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public final class AuditHasher {

    public static final String GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private AuditHasher() {}

    public static String canonicalJson(Map<String, ?> details) {
        if (details == null || details.isEmpty()) {
            return "{}";
        }
        try {
            TreeMap<String, Object> sorted = new TreeMap<>(details);
            return JSON.writeValueAsString(sorted);
        } catch (Exception e) {
            return "{}";
        }
    }

    public static String canonicalJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank() || rawJson.trim().equals("{}")) {
            return "{}";
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = JSON.readValue(rawJson, Map.class);
            return canonicalJson(map);
        } catch (Exception e) {
            return rawJson.trim();
        }
    }

    public static String computeHash(String prevHash,
                                     UUID id,
                                     Instant occurredAt,
                                     String actorAccountId,
                                     ActorKind actorKind,
                                     UUID projectId,
                                     String action,
                                     String targetType,
                                     String targetId,
                                     String rawDetails) {
        String safePrev = (prevHash != null && !prevHash.isBlank()) ? prevHash : GENESIS_HASH;
        String safeDetails = canonicalJson(rawDetails);
        long epochMillis = occurredAt != null ? occurredAt.toEpochMilli() : 0L;
        String projStr = projectId != null ? projectId.toString() : "";

        String payload = safePrev + ":"
                + id + ":"
                + epochMillis + ":"
                + actorAccountId + ":"
                + actorKind.name() + ":"
                + projStr + ":"
                + action + ":"
                + targetType + ":"
                + targetId + ":"
                + safeDetails;

        return sha256Hex(payload);
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
