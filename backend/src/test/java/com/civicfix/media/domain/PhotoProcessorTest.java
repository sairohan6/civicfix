package com.civicfix.media.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.civicfix.TestPhotos;
import com.civicfix.common.errors.InvalidFieldException;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PhotoProcessorTest {

    private final PhotoProcessor processor = new PhotoProcessor();

    @Test
    void dropsMetadata() {
        byte[] upload = TestPhotos.withExif(TestPhotos.jpeg(), 1);
        assertThat(text(upload)).contains(TestPhotos.HIDDEN_TEXT);

        assertThat(text(processor.toCleanJpeg(upload))).doesNotContain(TestPhotos.HIDDEN_TEXT, "Exif");
    }

    /** The stored picture is 40 by 20 with red on the left. Expected: where red belongs when upright. */
    @ParameterizedTest
    @CsvSource({
        "1, LEFT", "2, RIGHT", "3, RIGHT", "4, LEFT",
        "5, TOP", "6, TOP", "7, BOTTOM", "8, BOTTOM"
    })
    void turnsThePhotoUpright(int orientation, String redSide) {
        BufferedImage result = TestPhotos.decode(
                processor.toCleanJpeg(TestPhotos.withExif(TestPhotos.jpeg(), orientation)));

        boolean sideways = orientation >= 5;
        assertThat(result.getWidth()).isEqualTo(sideways ? 20 : 40);
        assertThat(result.getHeight()).isEqualTo(sideways ? 40 : 20);
        int midX = result.getWidth() / 2;
        int midY = result.getHeight() / 2;
        int rgb = switch (redSide) {
            case "LEFT" -> result.getRGB(3, midY);
            case "RIGHT" -> result.getRGB(result.getWidth() - 4, midY);
            case "TOP" -> result.getRGB(midX, 3);
            default -> result.getRGB(midX, result.getHeight() - 4);
        };
        assertThat(new Color(rgb).getRed()).isGreaterThan(200);
        assertThat(new Color(rgb).getBlue()).isLessThan(60);
    }

    @Test
    void shrinksLargePhotosAndKeepsTheirShape() {
        BufferedImage result = TestPhotos.decode(processor.toCleanJpeg(TestPhotos.of("jpeg", 5000, 2500)));

        assertThat(result.getWidth()).isEqualTo(PhotoProcessor.MAX_SIDE);
        assertThat(result.getHeight()).isEqualTo(PhotoProcessor.MAX_SIDE / 2);
    }

    @Test
    void convertsPngToJpeg() {
        assertThat(processor.toCleanJpeg(TestPhotos.of("png", 40, 20)))
                .startsWith((byte) 0xFF, (byte) 0xD8, (byte) 0xFF);
    }

    @Test
    void refusesOtherFileTypesAndDamagedPhotos() {
        assertRefused("<svg onload=alert(1)>".getBytes(StandardCharsets.UTF_8), "JPEG or PNG");
        assertRefused(new byte[0], "JPEG or PNG");
        assertRefused(TestPhotos.of("gif", 10, 10), "JPEG or PNG");
        assertRefused(Arrays.copyOf(TestPhotos.jpeg(), 30), "could not be read");
    }

    @Test
    void refusesAPictureThatClaimsTooManyPixelsWithoutDecodingIt() {
        byte[] png = TestPhotos.of("png", 10, 10);
        // Width and height are the first two integers of the IHDR chunk; its checksum follows.
        java.nio.ByteBuffer.wrap(png).putInt(16, 50_000).putInt(20, 50_000);
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(png, 12, 17);
        java.nio.ByteBuffer.wrap(png).putInt(29, (int) crc.getValue());

        assertRefused(png, "too large");
    }

    private void assertRefused(byte[] upload, String reason) {
        assertThatThrownBy(() -> processor.toCleanJpeg(upload))
                .isInstanceOf(InvalidFieldException.class)
                .hasMessageContaining(reason);
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }
}
