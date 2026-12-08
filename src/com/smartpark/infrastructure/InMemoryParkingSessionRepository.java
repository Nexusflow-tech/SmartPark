package com.smartpark.infrastructure;

import com.smartpark.application.ParkingSessionRepository;
import com.smartpark.domain.ParkingSession;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Bellek içi depo. Uygulama kapanınca kayıtlar kaybolur (kalıcı kayıt: SQLite aşaması). */
public class InMemoryParkingSessionRepository implements ParkingSessionRepository {

    private final Map<String, ParkingSession> byId = new LinkedHashMap<>();

    @Override
    public Optional<ParkingSession> findActiveByPlate(String plate) {
        return byId.values().stream()
                .filter(ParkingSession::isActive)
                .filter(s -> s.vehicle().plate().equals(plate))
                .findFirst();
    }

    @Override
    public Optional<ParkingSession> findLatestByPlate(String plate) {
        ParkingSession latest = null;
        for (ParkingSession s : byId.values()) { // ekleme sırası korunur
            if (s.vehicle().plate().equals(plate)) {
                latest = s;
            }
        }
        return Optional.ofNullable(latest);
    }

    @Override
    public List<ParkingSession> findAllActive() {
        List<ParkingSession> active = new ArrayList<>();
        for (ParkingSession s : byId.values()) {
            if (s.isActive()) {
                active.add(s);
            }
        }
        return active;
    }

    @Override
    public void save(ParkingSession session) {
        byId.put(session.id(), session);
    }
}
