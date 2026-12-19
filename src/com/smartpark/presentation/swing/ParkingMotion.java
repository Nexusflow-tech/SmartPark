package com.smartpark.presentation.swing;

/** Bir park sırasındaki manevra. Açı, aracın burnunun baktığı yöndür. */
record ParkingMotion(double x, double y, double angle) {
    static final int LANE = 46;
    static final int TURN_MS = 1050;
    static final int PAUSE_MS = 140;
    static int parkedY(int height) { return (height - LANE - 12) / 2; }
    static int length(int height) { return Math.min(88, height - LANE - 34); }

    record Route(int center, int width, int height, int rowWidth, boolean entering) {
        int laneY() { return height - LANE / 2; }
        int radius() { return Math.min(48, (width - length(height)) / 2 - 3); }
        int junction() { return center - radius(); }
        int start() { return entering ? -length(height) : junction(); }
        int end() { return entering ? junction() : rowWidth + length(height); }
        int driveMs() { return 450 + Math.min(1350, (end() - start()) * 2); }
        int durationMs() { return driveMs() + TURN_MS + (entering ? 0 : PAUSE_MS); }

        ParkingMotion at(long ms) {
            if (entering) {
                if (ms < driveMs()) return drive(ms);
                return turn(ms - driveMs());
            }
            // Aynı yayı geri viteste izle, ileri vitese geçmeden önce dur.
            if (ms <= TURN_MS) return turn(TURN_MS - ms);
            return drive(ms - TURN_MS - PAUSE_MS);
        }

        private ParkingMotion drive(long ms) {
            double t = ease(ms, driveMs());
            return new ParkingMotion(start() + (end() - start()) * t, laneY(), 0);
        }

        private ParkingMotion turn(long ms) {
            if (ms <= 0) return new ParkingMotion(junction(), laneY(), 0);
            if (ms >= TURN_MS) return new ParkingMotion(center, parkedY(height), -Math.PI / 2);
            double r = radius();
            double arc = Math.PI * r / 2;
            double distance = ease(ms, TURN_MS) * (arc + laneY() - r - parkedY(height));
            if (distance >= arc) {
                return new ParkingMotion(center, laneY() - r - (distance - arc), -Math.PI / 2);
            }
            double angle = distance / r;
            return new ParkingMotion(junction() + r * Math.sin(angle),
                    laneY() - r * (1 - Math.cos(angle)), -angle);
        }

        private static double ease(long ms, int duration) {
            double t = Math.clamp((double) ms / duration, 0, 1);
            return t * t * (3 - 2 * t);
        }
    }
}
