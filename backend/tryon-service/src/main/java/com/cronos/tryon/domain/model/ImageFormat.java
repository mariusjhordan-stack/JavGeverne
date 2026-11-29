package com.cronos.tryon.domain.model;

import java.util.Arrays;
import java.util.Optional;

/** The picture formats accepted for upload. Stored photos are always JPEG. */
public enum ImageFormat {
    JPEG, PNG;

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    /** Recognises the file by its first bytes; the name and content type the browser declared are not trusted. */
    public static Optional<ImageFormat> detect(byte[] data) {
        if (data == null) {
            return Optional.empty();
        }
        if (data.length >= 3 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return Optional.of(JPEG);
        }
        if (data.length >= PNG_SIGNATURE.length
                && Arrays.equals(data, 0, PNG_SIGNATURE.length, PNG_SIGNATURE, 0, PNG_SIGNATURE.length)) {
            return Optional.of(PNG);
        }
        return Optional.empty();
    }
}
