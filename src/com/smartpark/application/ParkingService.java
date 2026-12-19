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
 *
 * <p><b>Ayarlar:</b> Kat/yer yerleşimi ve tarife görevli tarafından değiştirilebilir. Kurallar:
 * yeni kat her zaman eklenebilir; var olan bir kat yalnızca içinde araç yokken değiştirilir veya silinir
 * (dolu bir yer hiçbir zaman kaybolmaz); yeni tarife yalnızca bundan sonra giren araçlara uygulanır,
 * içerideki her araç girişteki tarifeyle öder. Değişiklik önce kaydedilir, sonra kullanılmaya başlanır.</p>
 */
public class ParkingService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    /** Görevli ekranından eklenebilecek en fazla kat sayısı. */
    public static final int MAX_FLOORS = 20;

    private final ParkingSettingsRepository settings;
    private final ParkingSessionRepository sessions;
    private final Clock clock;
    private final SlotAllocationStrategy allocation;
    private ParkingLot lot;          // güncel yerleşim (değişince yeni nesne atanır)
    private HourlyTariff tariff;     // yeni girişlere uygulanacak tarife

    /**
     * Ayarları {@code settings}'ten okur ve kayıtlı aktif araçların bu yerleşimde gerçekten var olan yerlerde
     * olduğunu kontrol eder; değilse uygulama açılmadan anlaşılır bir hata verir.
     */
    public ParkingService(ParkingSettingsRepository settings, ParkingSessionRepository sessions, Clock clock,
                          SlotAllocationStrategy allocation) {
        this.settings = settings;
        this.sessions = sessions;
        this.clock = clock;
        this.allocation = allocation;
        ParkingSettings loaded = settings.load();
        this.lot = loaded.lot();
        this.tariff = loaded.tariff();
        verifyActiveSessionsFit(lot);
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

        ParkingSession session = ParkingSession.start(UUID.randomUUID().toString(), vehicle, slot, tariff, now());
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
        if (parkedTime.isNegative()) {
            throw new ParkingException(Reason.EXIT_BEFORE_ENTRY,
                    normalized + " için çıkış yapılamadı. Sistem saati giriş zamanından önce. "
                            + "Kaydınız açık. Bilgisayarın tarih ve saatini kontrol edip tekrar deneyin.");
        }
        HourlyTariff entryTariff = active.tariff(); // içerideki araç girişteki tarifeyle öder
        long hours = entryTariff.billableHours(parkedTime);
        BigDecimal fee = entryTariff.feeFor(parkedTime).add(active.surcharge());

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

    public synchronized ParkingLot lot() {
        return lot;
    }

    /** Yeni girişlere uygulanacak güncel tarife. */
    public synchronized HourlyTariff tariff() {
        return tariff;
    }

    // --- ayarlar ---

    /** Tarifeyi değiştirir. Yalnızca bundan sonra giren araçlara uygulanır. */
    public synchronized HourlyTariff changeTariff(BigDecimal entryFee, BigDecimal hourlyRate) {
        HourlyTariff changed;
        try {
            changed = new HourlyTariff(entryFee, hourlyRate);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ParkingException(Reason.INVALID_INPUT, e.getMessage());
        }
        settings.save(new ParkingSettings(lot, changed));
        tariff = changed;
        return changed;
    }

    /** Yeni kat ekler (numarası en büyük kat + 1). İçeride araç olsa da eklenebilir. */
    public synchronized ParkingFloor addFloor(int small, int standard, int large) {
        if (lot.floors().size() >= MAX_FLOORS) {
            throw new ParkingException(Reason.LAYOUT_CHANGE_REJECTED, "En fazla " + MAX_FLOORS + " kat tanımlanabilir.");
        }
        ParkingFloor floor = newFloor(lot.nextFloorNumber(), small, standard, large);
        applyLayout(lot.withFloor(floor));
        return floor;
    }

    /** Bir katın yer sayılarını değiştirir. Yalnızca katta araç yokken yapılabilir. */
    public synchronized ParkingFloor updateFloor(int number, int small, int standard, int large) {
        requireEmptyFloor(number, "değiştirilebilir");
        ParkingFloor floor = newFloor(number, small, standard, large);
        applyLayout(lot.withFloor(floor));
        return floor;
    }

    /** Bir katı kaldırır. Katta araç yoksa ve başka en az bir kat varsa yapılabilir; diğer katların numarası değişmez. */
    public synchronized void removeFloor(int number) {
        requireEmptyFloor(number, "silinebilir");
        if (lot.floors().size() == 1) {
            throw new ParkingException(Reason.LAYOUT_CHANGE_REJECTED, "Son kat silinemez; otoparkta en az bir kat olmalı.");
        }
        applyLayout(lot.withoutFloor(number));
    }

    public SlotAllocationStrategy allocationStrategy() {
        return allocation;
    }

    // --- yardımcılar ---

    private ParkingFloor newFloor(int number, int small, int standard, int large) {
        try {
            return ParkingFloor.withCounts(number, small, standard, large);
        } catch (IllegalArgumentException e) {
            throw new ParkingException(Reason.INVALID_INPUT, e.getMessage());
        }
    }

    private void requireEmptyFloor(int number, String action) {
        if (lot.floor(number).isEmpty()) {
            throw new ParkingException(Reason.LAYOUT_CHANGE_REJECTED, "Kat " + number + " yok.");
        }
        long parked = sessions.findAllActive().stream().filter(s -> s.slot().floorNumber() == number).count();
        if (parked > 0) {
            throw new ParkingException(Reason.LAYOUT_CHANGE_REJECTED, "Kat " + number + " boş değil (içeride "
                    + parked + " araç var). Kat yalnızca boşken " + action + "; önce bu araçların çıkışını yapın.");
        }
    }

    /** Önce kaydeder, sonra kullanır: kayıt başarısız olursa ekrandaki yerleşim değişmez. */
    private void applyLayout(ParkingLot changed) {
        verifyActiveSessionsFit(changed); // kurallar zaten engeller; bu son kontroldür
        settings.save(new ParkingSettings(changed, tariff));
        lot = changed;
    }

    private void verifyActiveSessionsFit(ParkingLot layout) {
        Map<String, ParkingSlot> byId = new HashMap<>();
        for (ParkingSlot slot : layout.allSlots()) {
            byId.put(slot.id(), slot);
        }
        for (ParkingSession s : sessions.findAllActive()) {
            ParkingSlot slot = byId.get(s.slot().id());
            if (slot == null || slot.size() != s.slot().size()) {
                throw new StorageException("Kayıtlı aktif araç " + s.vehicle().plate() + " " + s.slot().describe()
                        + " yerinde görünüyor, ama bu yer otopark yerleşiminde yok. Veritabanı dosyasını kontrol edin.",
                        null);
            }
        }
    }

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
