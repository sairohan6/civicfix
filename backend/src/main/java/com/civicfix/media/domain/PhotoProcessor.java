package com.civicfix.media.domain;

import com.civicfix.common.errors.InvalidFieldException;
import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.stereotype.Component;

/**
 * Turns an untrusted upload into a clean JPEG. Only pixels are copied, so GPS position, camera details
 * and anything hidden in the file are gone from the result.
 */
@Component
class PhotoProcessor {

    static final int MAX_SIDE = 2048;
    private static final long MAX_PIXELS = 60_000_000;
    private static final float QUALITY = 0.85f;

    byte[] toCleanJpeg(byte[] upload) {
        String format = formatOf(upload);
        try {
            BufferedImage decoded = decode(upload, format);
            return encode(redraw(decoded, orientationOf(upload)));
        } catch (IOException | RuntimeException e) {
            if (e instanceof InvalidFieldException invalid) {
                throw invalid;
            }
            // Decoders throw many exception types on damaged input.
            throw invalid("This photo could not be read. Try another one.");
        }
    }

    /** Looks at the bytes. The file name and declared content type are chosen by the client. */
    private static String formatOf(byte[] b) {
        if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "jpeg";
        }
        if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "png";
        }
        throw invalid("Photos must be JPEG or PNG files.");
    }

    private static BufferedImage decode(byte[] upload, String format) throws IOException {
        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(format);
        ImageReader reader = readers.next();
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(upload))) {
            reader.setInput(input, true, true);
            int width = reader.getWidth(0);
            int height = reader.getHeight(0);
            // Checked from the header, before decoding: a tiny file can claim an enormous picture.
            if ((long) width * height > MAX_PIXELS) {
                throw invalid("This photo is too large. Use one under 60 megapixels.");
            }
            // Skip pixels while decoding, so a 50 megapixel photo does not need 200 MB of memory.
            ImageReadParam param = reader.getDefaultReadParam();
            int step = Math.max(1, Math.max(width, height) / MAX_SIDE);
            param.setSourceSubsampling(step, step, 0, 0);
            return reader.read(0, param);
        } finally {
            reader.dispose();
        }
    }

    private static int orientationOf(byte[] upload) {
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(upload));
            ExifIFD0Directory exif = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            Integer value = exif == null ? null : exif.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
            return value == null ? 1 : value;
        } catch (Exception e) {
            return 1; // Damaged metadata is no reason to refuse a readable photo.
        }
    }

    private static BufferedImage redraw(BufferedImage source, int orientation) {
        double scale = Math.min(1.0, (double) MAX_SIDE / Math.max(source.getWidth(), source.getHeight()));
        int w = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(source.getHeight() * scale));
        boolean sideways = orientation >= 5 && orientation <= 8;

        BufferedImage target = new BufferedImage(sideways ? h : w, sideways ? w : h, BufferedImage.TYPE_3BYTE_BGR); // what the encoder reads fastest
        Graphics2D g = target.createGraphics();
        g.setColor(Color.WHITE); // shows through transparent PNGs
        g.fillRect(0, 0, target.getWidth(), target.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.transform(uprightTransform(orientation, w, h));
        g.drawImage(source, 0, 0, w, h, null);
        g.dispose();
        return target;
    }

    /** The eight EXIF orientations: matrix values map stored pixels (w by h) to upright ones. */
    private static AffineTransform uprightTransform(int orientation, int w, int h) {
        return switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);
            default -> new AffineTransform();
        };
    }

    private static byte[] encode(BufferedImage image) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(QUALITY);
            writer.setOutput(output);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    private static InvalidFieldException invalid(String message) {
        return new InvalidFieldException("photos", message);
    }
}
