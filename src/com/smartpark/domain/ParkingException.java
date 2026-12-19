package com.smartpark.domain;

/**
 * Bir iş kuralı ihlal edildiğinde fırlatılır. Mesaj doğrudan görevliye gösterilebilecek
 * biçimde yazılır; {@link Reason} ise testlerin ve arayüzün hatanın türünü ayırt etmesini sağlar.
 */
public class ParkingException extends RuntimeException {

    public enum Reason {
        /** Plaka veya boyut girişi geçersiz. */
        INVALID_INPUT,
        /** Araç zaten otoparkta (aktif oturumu var). */
        ALREADY_PARKED,
        /** Araca uygun boş yer yok. */
        NO_SUITABLE_SLOT,
        /** Çıkış için aktif oturum bulunamadı (bilinmeyen veya zaten çıkmış araç). */
        NO_ACTIVE_SESSION,
        /** Sistem saati aktif oturumun başlangıcından geride. */
        EXIT_BEFORE_ENTRY,
        /** Kat veya yerleşim değişikliği yapılamaz (kat dolu, kat yok, son kat silinemez...). */
        LAYOUT_CHANGE_REJECTED
    }

    private static final long serialVersionUID = 1L;

    private final Reason reason;

    public ParkingException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
