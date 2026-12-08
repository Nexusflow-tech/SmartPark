package com.smartpark.domain.allocation;

import com.smartpark.domain.ParkingSlot;
import com.smartpark.domain.VehicleSize;

import java.util.List;
import java.util.Optional;

/**
 * Tahsis yöntemi (Strategy kalıbı). Uygunluk kuralı (boş mu, araç sığıyor mu) ortaktır ve
 * stratejiye gelmeden uygulanır: strateji yalnızca hazır <b>aday</b> listesinden birini seçer.
 * Strateji hiçbir durumu değiştirmez; seçimi kaydetmek servisin işidir.
 */
public interface SlotAllocationStrategy {

    /** Ekranda ve raporda gösterilen ad. */
    String name();

    /**
     * @param vehicleSize araç boyutu
     * @param candidates  boş ve araca uygun yerler, sabit liste sırasıyla (değiştirilemez liste)
     * @return seçilen yer; aday yoksa boş
     */
    Optional<ParkingSlot> choose(VehicleSize vehicleSize, List<ParkingSlot> candidates);
}
