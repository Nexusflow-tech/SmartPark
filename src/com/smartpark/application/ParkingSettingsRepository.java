package com.smartpark.application;

/**
 * Yerleşim ve tarifenin saklandığı yer. Kalıcı uygulamada ayarlar, kapatıp açınca aynen gelir.
 */
public interface ParkingSettingsRepository {

    /** Güncel ayarlar. Henüz hiç kaydedilmemişse uygulamanın kurulumda verdiği varsayılanlar döner. */
    ParkingSettings load();

    /** Ayarların tamamını tek seferde kaydeder (ya hepsi yazılır ya hiçbiri). */
    void save(ParkingSettings settings);
}
