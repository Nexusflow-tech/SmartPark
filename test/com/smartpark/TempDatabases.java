package com.smartpark;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Testler için geçici SQLite dosyaları; test sonunda silinir. */
public final class TempDatabases {

    private static final List<Path> created = new ArrayList<>();

    private TempDatabases() {
    }

    public static Path newFile() {
        try {
            Path file = Files.createTempFile("smartpark-test-", ".db");
            Files.delete(file); // SQLite dosyayı kendisi oluştursun
            created.add(file);
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static void deleteAll() {
        for (Path file : created) {
            try {
                Files.deleteIfExists(file);
                Files.deleteIfExists(Path.of(file + ".lock"));
            } catch (IOException ignored) {
                // Windows'ta dosya hâlâ kilitliyse işletim sistemi geçici klasörü temizler
            }
        }
        created.clear();
    }
}
