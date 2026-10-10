package com.ruoyi.server.provider.money;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** 仅输出单向摘要；长度前缀避免不同字段组合产生歧义。 */
public final class MoneyNotificationDigests {
    private MoneyNotificationDigests() {}
    public static String parts(Object... parts) {
        MessageDigest digest = sha();
        for (Object part : parts) {
            if (part == null) { digest.update(ByteBuffer.allocate(4).putInt(-1).array()); continue; }
            byte[] value = String.valueOf(part).getBytes(StandardCharsets.UTF_8);
            digest.update(ByteBuffer.allocate(4).putInt(value.length).array()); digest.update(value);
        }
        return HexFormat.of().formatHex(digest.digest());
    }
    public static Payload body(String body) {
        byte[] bytes = (body == null ? "" : body).getBytes(StandardCharsets.UTF_8);
        return new Payload(HexFormat.of().formatHex(sha().digest(bytes)), bytes.length);
    }
    public static Payload form(Map<String, String[]> parameters) {
        var fields = new ArrayList<Object>(); long bytes = 0;
        for (var entry : new TreeMap<>(parameters).entrySet()) {
            fields.add(entry.getKey()); bytes += entry.getKey().getBytes(StandardCharsets.UTF_8).length;
            String[] values = entry.getValue(); fields.add(values == null ? -1 : values.length);
            if (values != null) for (String value : values) {
                fields.add(value); if (value != null) bytes += value.getBytes(StandardCharsets.UTF_8).length;
            }
        }
        return new Payload(parts(fields.toArray()), Math.min(bytes, Integer.MAX_VALUE));
    }
    private static MessageDigest sha() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (Exception error) { throw new IllegalStateException("SHA-256 unavailable"); }
    }
    public record Payload(String sha256, long bytes) {}
}
