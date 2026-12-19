package com.smartpark.presentation.swing;

/** Bir park sırasındaki manevra. Açı, aracın burnunun baktığı yöndür. */
record ParkingMotion(double x, double y, double angle) {
    static int bayHeight(int height) { return Math.max(0, (height - Math.clamp(height / 4, 76, 112)) / 2); }
    static final int TURN_MS = 1250;
    static final int PAUSE_MS = 140;
    static int length(int bayHeight) { return Math.clamp(bayHeight - 34, 1, 164); }
    static int parkedY(int bayHeight, boolean lower) {
        int upperY = (bayHeight - 13) / 2;
        return lower ? bayHeight - upperY : upperY;
    }

    record Route(int center, int width, int height, int rowWidth, boolean entering, boolean lower) {
        int laneY() { return height / 2; }
        int destinationY() {
            int bay = bayHeight(height);
            return (lower ? height - bay : 0) + parkedY(bay, lower);
        }
        int radius() { return Math.min(110, width / 2); }
        int junction() { return center - radius(); }
        int start() { return entering ? -length(bayHeight(height)) : junction(); }
        int end() { return entering ? junction() : rowWidth + length(bayHeight(height)); }
        int driveMs() { return 400 + Math.min(1450, (end() - start()) * 2); }
        int durationMs() { return driveMs() + TURN_MS + (entering ? 0 : PAUSE_MS); }

        ParkingMotion at(double ms) {
            if (entering) {
                if (ms < driveMs()) return drive(ms);
                double t = Math.clamp((ms - driveMs()) / TURN_MS, 0, 1);
                // Dönüşe hız kesmeden gir, park çizgisinde yumuşakça dur.
                return turn(t + t * t * (1 - t));
            }
            if (ms <= TURN_MS) return turn(1 - ease(ms, TURN_MS));
            return drive(ms - TURN_MS - PAUSE_MS);
        }

        private ParkingMotion drive(double ms) {
            double t = Math.clamp(ms / driveMs(), 0, 1);
            double distance = end() - start();
            // Kübik Hermite eğrisinin son hızı, dönüş eğrisinin başlangıç hızıyla aynı.
            double speed = entering ? 1.8 * radius() / TURN_MS : 0;
            double x = start() + distance * ease(ms, driveMs()) + speed * driveMs() * t * t * (t - 1);
            return new ParkingMotion(x, laneY(), 0);
        }

        /** Bézier eğrisinin teğeti aracın yönünü verir. */
        private ParkingMotion turn(double t) {
            if (t <= 0) return new ParkingMotion(junction(), laneY(), 0);
            if (t >= 1) return new ParkingMotion(center, destinationY(), lower ? Math.PI / 2 : -Math.PI / 2);
            double u = 1 - t;
            double depth = laneY() - destinationY();
            double x = center - radius() * (u*u*u + 1.2*u*u*t);
            double y = laneY() - depth * (1.2*u*t*t + t*t*t);
            double dx = radius() * (1.8*u*u + 2.4*u*t);
            double dy = -depth * (2.4*u*t + 1.8*t*t);
            return new ParkingMotion(x, y, Math.atan2(dy, dx));
        }

        private static double ease(double ms, int duration) {
            double t = Math.clamp(ms / duration, 0, 1);
            return t * t * (3 - 2 * t);
        }
    }
}
