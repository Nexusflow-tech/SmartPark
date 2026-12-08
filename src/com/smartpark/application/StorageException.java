package com.smartpark.application;

/**
 * Kayıt deposu bir işlemi yapamadığında fırlatılır (dosya açılamadı, veritabanı kuralı ihlal edildi vb.).
 * İş kuralı hatası değildir; görevliye "kayıt yapılamadı" olarak gösterilir.
 */
public class StorageException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
