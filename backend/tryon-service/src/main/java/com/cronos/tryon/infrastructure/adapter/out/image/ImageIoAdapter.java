package com.cronos.tryon.infrastructure.adapter.out.image;

import com.cronos.tryon.application.port.out.EncodedImage;
import com.cronos.tryon.application.port.out.ImagePort;
import com.cronos.tryon.application.port.out.ImageSize;
import com.cronos.tryon.domain.model.ImageFormat;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.concurrent.Semaphore;

/**
 * The JDK's ImageIO behind the ImagePort. Each format is read only by its own reader, so a file is never decoded as
 * something other than what its first bytes say. Streams stay in memory: nothing is written to disk.
 */
@Component
class ImageIoAdapter implements ImagePort {

    // A 4096 px picture takes about 70 MB once decoded; two at a time keep the service inside its 384 MB container.
    private final Semaphore decoding = new Semaphore(2, true);

    @Override
    public Optional<ImageSize> readSize(byte[] data, ImageFormat format) {
        ImageReader reader = readerFor(format);
        try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            reader.setInput(in, true, true);
            return Optional.of(new ImageSize(reader.getWidth(0), reader.getHeight(0)));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        } finally {
            reader.dispose();
        }
    }

    @Override
    public Optional<EncodedImage> toJpeg(byte[] data, ImageFormat format, int maxSide, float quality) {
        decoding.acquireUninterruptibly();
        try {
            Optional<BufferedImage> decoded = decode(data, format);
            if (decoded.isEmpty()) {
                return Optional.empty();
            }
            BufferedImage canvas = flatten(decoded.get(), maxSide);
            return Optional.of(new EncodedImage(encode(canvas, quality), canvas.getWidth(), canvas.getHeight()));
        } finally {
            decoding.release();
        }
    }

    private static Optional<BufferedImage> decode(byte[] data, ImageFormat format) {
        ImageReader reader = readerFor(format);
        try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            reader.setInput(in, true, true); // metadata is ignored: it is never kept
            return Optional.of(reader.read(0));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        } finally {
            reader.dispose();
        }
    }

    /** An opaque RGB copy on white (transparent areas become white), scaled down so that the longest side fits. */
    private static BufferedImage flatten(BufferedImage source, int maxSide) {
        double scale = Math.min(1.0, (double) maxSide / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
            g.drawImage(source, 0, 0, width, height, null);
        } finally {
            g.dispose();
        }
        return canvas;
    }

    /** A fresh JPEG with no metadata of the upload: only the plain JFIF header the writer always adds. */
    private static byte[] encode(BufferedImage canvas, float quality) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);
        ByteArrayOutputStream out = new ByteArrayOutputStream(256 * 1024);
        try (ImageOutputStream ios = new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(canvas, null, null), param);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    private static ImageReader readerFor(ImageFormat format) {
        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(format == ImageFormat.PNG ? "png" : "jpeg");
        if (!readers.hasNext()) {
            throw new IllegalStateException("No ImageIO reader for " + format);
        }
        return readers.next();
    }
}
