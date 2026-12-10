package org.ashwin.saas_streamhost.service;

import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Helpers for computing file digests without duplicating hashing logic across media services.
 */
final class MediaMetadataUtils {

    private MediaMetadataUtils() {
    }

    static DigestInputStream wrapSha256(InputStream in) {
        return new DigestInputStream(in, newSha256());
    }

    static String sha256Hex(byte[] data) {
        return HexFormat.of().formatHex(newSha256().digest(data));
    }

    static String toHex(MessageDigest digest) {
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }
}
