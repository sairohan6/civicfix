package com.civicfix.common.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public final class Uploads {

    private Uploads() {}

    public static List<byte[]> bytes(List<MultipartFile> files) {
        return files.stream().map(Uploads::bytes).toList();
    }

    private static byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
