package com.smartpark.application;

import com.smartpark.domain.ParkingSession;

import java.util.List;
import java.util.Optional;

/**
 * Park oturumlarının saklandığı yer. Uygulama katmanı yalnızca bu arayüzü bilir;
 * şimdilik bellek içi, ileride SQLite uygulaması {@code infrastructure} paketinde yer alır.
 */
public interface ParkingSessionRepository {

    Optional<ParkingSession> findActiveByPlate(String plate);

    /** Plakaya ait en son oturum (aktif ya da kapanmış). Hata mesajlarını açıklayıcı yapmak için. */
    Optional<ParkingSession> findLatestByPlate(String plate);

    List<ParkingSession> findAllActive();

    /** Yeni oturumu ekler veya aynı kimlikli oturumu günceller. */
    void save(ParkingSession session);
}
