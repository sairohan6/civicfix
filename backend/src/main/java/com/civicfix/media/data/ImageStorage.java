package com.civicfix.media.data;

import com.civicfix.media.domain.MediaProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Photos as files in one folder. Names are random, so they reveal nothing and never clash. */
@Component
public class ImageStorage {

    private static final Pattern KEY = Pattern.compile("[0-9a-f-]{36}\\.jpg");

    private final Path directory;

    ImageStorage(MediaProperties properties) throws IOException {
        this.directory = Files.createDirectories(properties.directory().toAbsolutePath());
    }

    public String write(byte[] jpeg) {
        String key = UUID.randomUUID() + ".jpg";
        try {
            Files.write(resolve(key), jpeg);
            return key;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public byte[] read(String key) {
        try {
            return Files.readAllBytes(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Only files this class named itself, so anything else placed in the folder is left alone. */
    public List<String> keysOlderThan(Instant cutoff) {
        List<String> keys = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                String name = file.getFileName().toString();
                if (KEY.matcher(name).matches() && Files.getLastModifiedTime(file).toInstant().isBefore(cutoff)) {
                    keys.add(name);
                }
            }
            return keys;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path resolve(String key) {
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Not a storage key");
        }
        return directory.resolve(key);
    }
}
