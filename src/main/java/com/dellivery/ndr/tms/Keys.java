package com.dellivery.ndr.tms;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class Keys {
    private Keys() {}

    /** Stored instead of the TMS key itself. */
    public static String tenantRef(String apiKey) {
        return sha256(apiKey).substring(0, 16);
    }

    /** Same intent gives the same key, even after a restart. */
    public static String idempotencyKey(String tenantRef, String awb, String ndrId, String action, String payload) {
        return sha256(String.join("\n", tenantRef, awb, ndrId, action, payload));
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
