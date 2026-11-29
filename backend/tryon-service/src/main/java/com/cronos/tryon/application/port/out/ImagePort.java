package com.cronos.tryon.application.port.out;

import com.cronos.tryon.domain.model.ImageFormat;

import java.util.Optional;

/** Reads and rewrites pictures (today: the JDK's ImageIO). */
public interface ImagePort {

    /** Width and height from the file header, without decoding the pixels; empty when the header cannot be read. */
    Optional<ImageSize> readSize(byte[] data, ImageFormat format);

    /**
     * Decodes the picture and writes it again as a JPEG of the given quality on an opaque white background, scaled
     * down so that its longest side is at most maxSide. Only the pixels survive: no EXIF, GPS or other metadata of the
     * upload. Empty when the pixels cannot be decoded.
     */
    Optional<EncodedImage> toJpeg(byte[] data, ImageFormat format, int maxSide, float quality);
}
