package com.cronos.tryon.domain.model;

import com.cronos.tryon.domain.exception.TryOnException;

/** Limits for try-on photos. */
public final class PhotoRules {

    /** Photos one customer can keep. */
    public static final int MAX_PHOTOS_PER_USER = 24;
    /** Every side of an upload must be within these, in pixels. */
    public static final int MIN_SIDE = 64;
    public static final int MAX_SIDE = 4096;
    /** Stored pictures are scaled down so that their longest side is at most this. */
    public static final int STORED_MAX_SIDE = 2048;
    public static final float JPEG_QUALITY = 0.9f;

    private PhotoRules() {}

    public static void checkSize(int width, int height) {
        if (Math.min(width, height) < MIN_SIDE) {
            throw invalidImage("The image must be at least " + MIN_SIDE + " px on each side");
        }
        if (Math.max(width, height) > MAX_SIDE) {
            throw invalidImage("The image must be at most " + MAX_SIDE + " px on each side");
        }
    }

    public static TryOnException invalidImage(String message) {
        return TryOnException.invalid(TryOnException.INVALID_IMAGE, message);
    }
}
