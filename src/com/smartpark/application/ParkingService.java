package com.smartpark.application;

import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingException;
import com.smartpark.domain.ParkingException.Reason;
import com.smartpark.domain.ParkingFloor;
import com.smartpark.domain.ParkingLot;
import com.smartpark.domain.ParkingSession;
import com.smartpark.domain.ParkingSlot;
import com.smartpark.domain.Vehicle;
import com.smartpark.domain.VehicleSize;
import com.smartpark.domain.allocation.SlotAllocationStrategy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Giriş, çıkış ve doluluk kullanım senaryoları. Konsol demosu ve (ileride) Swing ekranı
 * yalnızca bu servisi çağırır; iş kuralları arayüzden bağımsızdır.
 *
 * <p>Yerin doluluğu ayrı bir bayrakta tutulmaz: aktif oturumu olan yer doludur. Bu yüzden
 * oturum kapanınca yer kendiliğinden boşalır.</p>
 */
public class ParkingService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final ParkingLot lot;
    private final ParkingSessionRepository sessions;
    private final HourlyTariff tariff;
    private final Clock clock;
    private final SlotAllocationStrategy allocation;

    public ParkingService(ParkingLot lot, ParkingSessionRepository sessions, HourlyTariff tariff, Clock clock,
                          SlotAllocationStrategy allocation) {
        this.lot = lot;
        this.sessions = sessions;
        this.tariff = tariff;
        this.clock = clock;
        this.allocation = allocation;
    }

    /** Araç girişi: uygun boş yeri seçer ve oturum açar. */
    public synchronized EntryResult checkIn(String plate, VehicleSize size) {
        Vehicle vehicle = new Vehicle(plate, size);
        Optional<ParkingSession> active = sessions.findActiveByPlate(vehicle.plate());
        if (active.isPresent()) {
            throw new ParkingException(Reason.ALREADY_PARKED,
                    vehicle.plate() + " plakalı araç zaten otoparkta: " + active.get().slot().describe()
                            + ", giriş " + TIME.format(active.get().entryTime()) + ".");
        }
        Set<String> occupied = occupiedSlotIds();
        List<ParkingSlot> candidates = lot.eligibleSlots(vehicle.size(), occupied);
        ParkingSlot slot = allocation.choose(vehicle.size(), candidates)
                .orElseThrow(() -> noSuitableSlot(vehicle, occupied));
        if (!candidates.contains(slot)) { // strateji aday dışı bir yer döndüremez
            throw new IllegalStateException(allocation.name() + " aday olmayan bir yer seçti: " + slot.id());
        }

        ParkingSession session = ParkingSession.start(UUID.randomUUID().toString(), vehicle, slot, now());
        sessions.save(session);
        return new EntryResult(session);
    }

    /** Araç çıkışı: aktif oturumu kapatır, ücreti hesaplar; yer boşalır. */
    public synchronized ExitResult checkOut(String plate) {
        String normalized = Vehicle.normalizePlate(plate);
        ParkingSession active = sessions.findActiveByPlate(normalized)
                .orElseThrow(() -> noActiveSession(normalized));

        LocalDateTime exitTime = now();
        Duration parkedTime = Duration.between(active.entryTime(), exitTime);
        long hours = tariff.billableHours(parkedTime);
        BigDecimal fee = tariff.feeFor(parkedTime);

        ParkingSession closed = active.close(exitTime, fee);
        sessions.save(closed);
        return new ExitResult(closed, parkedTime, hours, fee);
    }

    /** Kat bazında ve toplam doluluk. */
    public synchronized OccupancyReport occupancy() {
        List<OccupancyReport.FloorOccupancy> floors = new ArrayList<>();
        for (FloorStatus floor : floorStatus()) { // tek kaynak: kat görünümü
            floors.add(new OccupancyReport.FloorOccupancy(floor.floorNumber(), floor.occupied(), floor.capacity()));
        }
        return new OccupancyReport(floors);
    }

    /**
     * Kat görünümü: her yer, sabit liste sırasıyla ve (doluysa) içindeki aracın oturumuyla.
     * Ekranın yerleşimi ile oturumları kendisinin eşleştirmesine gerek kalmaz.
     */
    public synchronized List<FloorStatus> floorStatus() {
        Map<String, ParkingSession> activeBySlot = new HashMap<>();
        for (ParkingSession s : sessions.findAllActive()) {
            activeBySlot.put(s.slot().id(), s);
        }
        List<FloorStatus> result = new ArrayList<>();
        for (ParkingFloor floor : lot.floors()) {
            List<FloorStatus.SlotStatus> slots = new ArrayList<>();
            for (ParkingSlot slot : floor.slots()) {
                slots.add(new FloorStatus.SlotStatus(slot, activeBySlot.get(slot.id())));
            }
            result.add(new FloorStatus(floor.number(), slots));
        }
        return result;
    }

    public synchronized List<ParkingSession> activeSessions() {
        return sessions.findAllActive();
    }

    public ParkingLot lot() {
        return lot;
    }

    public HourlyTariff tariff() {
        return tariff;
    }

    public SlotAllocationStrategy allocationStrategy() {
        return allocation;
    }

    // --- yardımcılar ---

    private Set<String> occupiedSlotIds() {
        Set<String> ids = new HashSet<>();
        for (ParkingSession s : sessions.findAllActive()) {
            ids.add(s.slot().id());
        }
        return ids;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }

    private ParkingException noSuitableSlot(Vehicle vehicle, Set<String> occupied) {
        Map<VehicleSize, Integer> freeBySize = new EnumMap<>(VehicleSize.class);
        for (ParkingSlot slot : lot.allSlots()) {
            if (!occupied.contains(slot.id())) {
                freeBySize.merge(slot.size(), 1, Integer::sum);
            }
        }
        if (freeBySize.isEmpty()) {
            return new ParkingException(Reason.NO_SUITABLE_SLOT, "Otopark tamamen dolu; boş park yeri yok.");
        }
        String freeText = freeBySize.entrySet().stream()
                .map(e -> e.getValue() + " " + e.getKey().label())
                .collect(Collectors.joining(", "));
        String allowed = java.util.Arrays.stream(VehicleSize.values())
                .filter(s -> s.canHold(vehicle.size()))
                .map(VehicleSize::label)
                .collect(Collectors.joining(" veya "));
        return new ParkingException(Reason.NO_SUITABLE_SLOT,
                vehicle.size().label() + " araç için uygun boş yer yok. Boş yerler: " + freeText
                        + ". " + vehicle.size().label() + " araç yalnızca " + allowed + " yere park edebilir.");
    }

    private ParkingException noActiveSession(String plate) {
        Optional<ParkingSession> latest = sessions.findLatestByPlate(plate);
        if (latest.isPresent()) {
            return new ParkingException(Reason.NO_ACTIVE_SESSION,
                    plate + " plakalı aracın aktif park kaydı yok; araç "
                            + TIME.format(latest.get().exitTime()) + " tarihinde çıkış yapmış.");
        }
        return new ParkingException(Reason.NO_ACTIVE_SESSION,
                plate + " plakasıyla kayıtlı bir giriş bulunamadı. Plakayı kontrol edin.");
    }
}
