package com.smartpark.presentation.console;

import com.smartpark.application.ParkingService;
import com.smartpark.application.StorageException;
import com.smartpark.bootstrap.SmartParkApp;
import com.smartpark.bootstrap.SmartParkSetup;
import com.smartpark.domain.ParkingException;
import com.smartpark.domain.ParkingSession;
import com.smartpark.domain.VehicleSize;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Locale;

/**
 * Konsol giriş noktası.
 * <ul>
 *   <li>Argümansız: görevli menüsü; kayıtlar {@code smartpark.db} dosyasında kalıcıdır.</li>
 *   <li>{@code --memory}, {@code --db=<dosya>}, {@code --first-fit}: bkz. {@link SmartParkSetup#fromArgs}.</li>
 *   <li>{@code --demo}: sabit saatli, tekrarlanabilir senaryo + strateji karşılaştırması.</li>
 * </ul>
 */
public final class ConsoleApp {

    public static void main(String[] args) throws IOException {
        if (args.length > 0 && args[0].equals("--demo")) {
            new ScriptedDemo(System.out).run();
            System.out.println();
            new StrategyComparisonDemo(System.out).run();
            return;
        }
        try (SmartParkApp app = SmartParkSetup.fromArgs(args).build()) {
            System.out.println("Kayıt yeri: " + app.storageDescription());
            new ConsoleApp(app.service()).loop(new BufferedReader(new InputStreamReader(System.in)));
        } catch (StorageException e) {
            System.err.println("SmartPark kayıt hatası. " + e.getMessage());
            System.exit(1);
        }
    }

    private final ParkingService service;

    ConsoleApp(ParkingService service) {
        this.service = service;
    }

    void loop(BufferedReader in) throws IOException {
        System.out.println("SmartPark - görevli konsolu");
        while (true) {
            System.out.println();
            System.out.println(ConsoleFormat.occupancy(service.occupancy()));
            System.out.println("1) Araç girişi   2) Araç çıkışı   3) Aktif araçlar   0) Kapat");
            String choice = ask(in, "Seçim");
            if (choice == null || choice.equals("0")) {
                System.out.println("Görüşmek üzere.");
                return;
            }
            try {
                switch (choice) {
                    case "1" -> {
                        String plate = ask(in, "Plaka");
                        VehicleSize size = parseSize(ask(in, "Boyut (K=Küçük, S=Standart, B=Büyük)"));
                        System.out.println(ConsoleFormat.entry(service.checkIn(plate, size)));
                    }
                    case "2" -> System.out.println(ConsoleFormat.exit(service.checkOut(ask(in, "Plaka"))));
                    case "3" -> {
                        for (ParkingSession s : service.activeSessions()) {
                            System.out.println("  " + s.vehicle() + " -> " + s.slot().describe());
                        }
                    }
                    default -> System.out.println("Geçersiz seçim.");
                }
            } catch (ParkingException e) {
                System.out.println("HATA: " + e.getMessage());
            } catch (StorageException e) {
                System.out.println("KAYIT HATASI: " + e.getMessage());
            }
        }
    }

    private static String ask(BufferedReader in, String prompt) throws IOException {
        System.out.print(prompt + ": ");
        String line = in.readLine();
        return line == null ? null : line.replace("﻿", "").trim(); // BOM gibi görünmez karakterleri at
    }

    /** Görevli girişini boyuta çevirir. Bu bir sunum kaygısıdır, bu yüzden domain'de değil burada. */
    static VehicleSize parseSize(String text) {
        String t = text == null ? "" : text.trim().toUpperCase(Locale.ROOT);
        return switch (t) {
            case "K", "KUCUK", "SMALL" -> VehicleSize.SMALL;
            case "S", "STANDART", "STANDARD" -> VehicleSize.STANDARD;
            case "B", "BUYUK", "LARGE" -> VehicleSize.LARGE;
            default -> throw new ParkingException(ParkingException.Reason.INVALID_INPUT,
                    "Geçersiz boyut: \"" + text + "\". K, S veya B girin.");
        };
    }
}
