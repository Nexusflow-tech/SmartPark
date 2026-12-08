package com.smartpark;

import com.smartpark.domain.ParkingException;

import java.util.Objects;

/**
 * Bağımlılıksız küçük test yardımcısı. JUnit indirmeden, yalnızca JDK ile
 * hem komut satırında hem Eclipse'te "Run As > Java Application" ile çalışır.
 */
public final class Check {

    private static int passed;
    private static int failed;

    private Check() {
    }

    public interface Body {
        void run() throws Exception;
    }

    public static void test(String name, Body body) {
        try {
            body.run();
            passed++;
            System.out.println("  OK    " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("  FAIL  " + name + " -> " + t);
        }
    }

    public static void equal(Object expected, Object actual, String what) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(what + ": beklenen <" + expected + "> ama gelen <" + actual + ">");
        }
    }

    public static void isTrue(boolean condition, String what) {
        if (!condition) {
            throw new AssertionError(what);
        }
    }

    /** İşlemin belirtilen sebeple ParkingException fırlatmasını bekler; hatayı döndürür. */
    public static ParkingException fails(ParkingException.Reason reason, Runnable action) {
        try {
            action.run();
        } catch (ParkingException e) {
            equal(reason, e.reason(), "hata sebebi");
            return e;
        }
        throw new AssertionError(reason + " hatası bekleniyordu ama işlem başarılı oldu");
    }

    public static int failed() {
        return failed;
    }

    public static int passed() {
        return passed;
    }
}
