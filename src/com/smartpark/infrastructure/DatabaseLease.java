package com.smartpark.infrastructure;

import com.smartpark.application.StorageException;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Yerel tek görevli modeli. Kilit dosyası kalır, işletim sistemi süreç bitince kilidi bırakır. */
public final class DatabaseLease implements AutoCloseable {
    private final FileChannel channel;

    private DatabaseLease(FileChannel channel) {
        this.channel = channel;
    }

    public static DatabaseLease acquire(Path database) {
        try {
            Path file = Files.exists(database) ? database.toRealPath() : database.toAbsolutePath().normalize();
            Path lock = file.resolveSibling(file.getFileName() + ".lock");
            FileChannel channel = FileChannel.open(lock, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            try {
                if (channel.tryLock() != null) return new DatabaseLease(channel);
            } catch (OverlappingFileLockException busy) {
                // Aynı JVM'deki diğer kurulum da farklı süreç gibi reddedilir.
            } catch (IOException | RuntimeException ex) {
                channel.close();
                throw ex;
            }
            channel.close();
            throw new StorageException("Bu veritabanı zaten açık. Önce diğer SmartPark penceresini kapatın.", null);
        } catch (IOException ex) {
            throw new StorageException("Veritabanı kilitlenemedi. Klasör izinlerini kontrol edin.", ex);
        }
    }

    @Override public void close() {
        try {
            channel.close();
        } catch (IOException ex) {
            throw new StorageException("Veritabanı kilidi bırakılamadı.", ex);
        }
    }
}
