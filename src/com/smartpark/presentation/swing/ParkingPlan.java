package com.smartpark.presentation.swing;

import com.smartpark.application.FloorStatus.SlotStatus;
import com.smartpark.domain.VehicleSize;
import com.smartpark.domain.Vehicle;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Random;

import static com.smartpark.presentation.swing.Theme.*;

/** Üstten görünüm. Araç rengi yalnızca çizim içindir, plaka aynı kaldıkça değişmez. */
final class ParkingPlan {
    private static final Color PAINT = new Color(0xEDF2F4);
    private static final Color YELLOW = new Color(0xFFCE56);
    private static final Color GLASS = new Color(0x132437);
    private static final Color[] COLORS = {new Color(0x50BCFF), new Color(0xFF595B),
            new Color(0xFFB333), new Color(0xE6F1FC), new Color(0x40DBBD), new Color(0xA598FF)};
    private static final TexturePaint ASPHALT = pavement();

    private ParkingPlan() {}

    private static TexturePaint pavement() {
        BufferedImage texture = new BufferedImage(96, 96, BufferedImage.TYPE_INT_RGB);
        Random noise = new Random(21);
        for (int y = 0; y < 96; y++) {
            for (int x = 0; x < 96; x++) {
                int v = 49 + noise.nextInt(12);
                texture.setRGB(x, y, new Color(v, v + 10, v + 22).getRGB());
            }
        }
        return new TexturePaint(texture, new Rectangle(0, 0, 96, 96));
    }

    static void draw(Graphics g, int w, int h, SlotStatus status, Color indicator, boolean highlighted,
                     boolean moving) {
        Graphics2D a = smooth(g);
        a.setPaint(ASPHALT);
        a.fillRect(0, 0, w, h);
        int road = h - ParkingMotion.LANE;
        int mid = w / 2;
        if (status == null) {
            a.setColor(new Color(255, 207, 80, 110));
            a.setStroke(new BasicStroke(4));
            for (int i = -road; i < w; i += 18) a.drawLine(i, road, i + road, 0);
        } else {
            if (highlighted) {
                a.setColor(new Color(47, 151, 245, 90));
                a.fillRect(0, 0, w, road);
            }
            a.setColor(moving ? YELLOW : highlighted ? new Color(0x86E4FF) : PAINT);
            a.fillRect(0, 5, w, 3);
            a.fillRect(0, 5, 2, road - 6);
            a.fillRect(w - 2, 5, 2, road - 6);
            a.fillRect(0, road - 4, 13, 3);
            a.fillRect(w - 13, road - 4, 13, 3);

            a.setFont(font(13, true));
            a.drawString(status.slot().id(), 12, 25);
            String caption = moving ? (status.isOccupied() ? "Giriş" : "Çıkış") : status.slot().size().label();
            a.setFont(font(12, moving));
            a.drawString(caption, w - 12 - a.getFontMetrics().stringWidth(caption), 25);
            a.setColor(indicator);
            a.fillOval(13, 32, 8, 8);
            int center = road / 2 + 3;
            if (!moving && status.isOccupied()) {
                var vehicle = status.activeSession().vehicle();
                vehicle(a, new ParkingMotion(mid, ParkingMotion.parkedY(h), -Math.PI / 2), h, vehicle);
                plate(a, mid, road - 11, vehicle.plate());
            } else if (!moving) {
                a.setFont(font(29, true));
                a.setColor(new Color(255, 255, 255, 145));
                centered(a, "P", mid, center + 10);
                a.setColor(new Color(0x88F6CD));
                a.setFont(font(13, true));
                centered(a, "BOŞ", mid, road - 9);
            }
        }
        // Her sıra kendi manevra şeridiyle biter.
        a.setColor(new Color(0, 0, 0, 45));
        a.fillRect(0, road, w, ParkingMotion.LANE);
        a.setColor(YELLOW);
        int y = road + ParkingMotion.LANE / 2 - 1;
        for (int x = 10; x < mid - 28; x += 31) {
            a.fillRect(x, y, 14, 2);
            a.fillRect(w - x - 14, y, 14, 2);
        }
        a.fillPolygon(new int[]{mid-16,mid+4,mid+4,mid+17,mid+4,mid+4,mid-16},
                new int[]{y-1,y-1,y-5,y+1,y+7,y+3,y+3}, 7);
        a.dispose();
    }

    static void vehicle(Graphics g, ParkingMotion pose, int height, Vehicle vehicle) {
        Graphics2D a = smooth(g);
        a.translate(pose.x(), pose.y());
        a.rotate(pose.angle());
        car(a, ParkingMotion.length(height), vehicle.size(), vehicle.plate());
        a.dispose();
    }

    private static void centered(Graphics2D a, String text, int x, int baseline) {
        a.drawString(text, x - a.getFontMetrics().stringWidth(text) / 2, baseline);
    }

    private static void plate(Graphics2D a, int x, int y, String text) {
        a.setFont(font(13, true));
        int width = a.getFontMetrics().stringWidth(text) + 20;
        a.setColor(WHITE);
        a.fillRoundRect(x - width/2, y - 9, width, 18, 5, 5);
        a.setColor(BLUE);
        a.fillRoundRect(x - width/2, y - 9, 6, 18, 4, 4);
        a.setColor(INK);
        centered(a, text, x + 2, y + 5);
    }

    /** Gövde, cam, tavan, aynalar ve farlar 120 x 56 birimlik yerel koordinatlarda çizilir. */
    private static void car(Graphics2D parent, int width, VehicleSize size, String plate) {
        Graphics2D a = (Graphics2D) parent.create();
        double scale = width / 120.0;
        double length = switch (size) {
            case SMALL -> .78;
            case STANDARD -> .92;
            case LARGE -> 1;
        };
        a.scale(scale * length, scale * (.65 + .35 * length));
        a.translate(-60, -28);
        Color body = COLORS[Math.floorMod(plate.hashCode(), COLORS.length)];
        Color edge = body.darker().darker();
        int back = size == VehicleSize.SMALL ? 14 : 22;
        int rounding = size == VehicleSize.LARGE ? 14 : 25;
        a.setColor(new Color(0, 0, 0, 110));
        a.fillRoundRect(1, 7, 119, 49, rounding, rounding);
        a.setColor(new Color(0x101723));
        for (int i : new int[]{14, 89}) {
            a.fillRoundRect(i, 2, 17, 8, 4, 4);
            a.fillRoundRect(i, 46, 17, 8, 4, 4);
        }
        a.setPaint(new LinearGradientPaint(0, 4, 0, 52, new float[]{0,.15f,.45f,.83f,1},
                new Color[]{edge,body,body.brighter(),body,edge}));
        a.fillRoundRect(2, 4, 116, 48, rounding, rounding);
        a.setColor(body);
        a.fillRoundRect(76, 0, 7, 56, 6, 6);
        a.setColor(GLASS);
        a.fillRoundRect(back, 7, 92 - back, 42, 15, 15);
        a.setColor(new Color(0x40586D));
        a.fillPolygon(new int[]{75,86,91,91,75}, new int[]{8,9,15,22,32}, 5);
        a.fillPolygon(new int[]{back+3,back+13,back+13,back+2}, new int[]{14,10,22,32},4);
        a.setColor(body);
        a.fillPolygon(new int[]{back+6,back+3,back+17,back+17}, new int[]{6,6,16,13},4);
        a.fillPolygon(new int[]{back+6,back+3,back+17,back+17}, new int[]{50,50,40,43},4);
        a.fillPolygon(new int[]{71,74,88,85}, new int[]{15,16,6,6},4);
        a.fillPolygon(new int[]{71,74,88,85}, new int[]{41,40,50,50},4);
        a.fillRect(53, 6, 3, 44);
        a.setPaint(new GradientPaint(0, 13, body.brighter(), 0, 43, body.darker()));
        a.fillRoundRect(back+11, 13, 65-back, 30, 10, 10);
        a.setColor(new Color(255,255,255,130));
        a.drawLine(95, 13, 109, 16);
        a.drawLine(95, 43, 109, 40);
        if (size == VehicleSize.LARGE) {
            a.setColor(edge);
            a.drawLine(35, 15, 70, 15);
            a.drawLine(35, 41, 70, 41);
        }
        for (int i : new int[]{10,36}) {
            a.setColor(GLASS);
            a.fillRoundRect(110, i-1, 7, 12, 5, 5);
            a.setColor(WHITE);
            a.fillRoundRect(111, i, 5, 10, 4, 4);
            a.setColor(new Color(0xAE1125));
            a.fillRoundRect(4, i, 5, 10, 4, 4);
            a.setColor(new Color(0xFF9073));
            a.fillRect(4, i+1, 2, 8);
        }
        a.dispose();
    }
}
