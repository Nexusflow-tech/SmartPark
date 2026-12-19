package com.smartpark.presentation.swing;

import com.smartpark.application.FloorStatus.SlotStatus;
import com.smartpark.domain.VehicleSize;
import com.smartpark.domain.Vehicle;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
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
                     boolean moving, boolean lower) {
        Graphics2D a = smooth(g);
        a.setPaint(ASPHALT);
        a.fillRect(0, 0, w, h);
        if (status == null) {
            a.setColor(new Color(255, 207, 80, 110));
            a.setStroke(new BasicStroke(4));
            for (int i = -h; i < w; i += 18) a.drawLine(i, h, i + h, 0);
            a.dispose();
            return;
        }
        if (highlighted) {
            a.setColor(new Color(47, 151, 245, 90));
            a.fillRect(0, 0, w, h);
        }
        a.setColor(moving ? YELLOW : highlighted ? new Color(0x86E4FF) : PAINT);
        int opening = lower ? 1 : h - 4;
        a.fillRect(0, lower ? h - 5 : 2, w, 3);
        a.fillRect(0, 1, 2, h - 2);
        a.fillRect(w - 2, 1, 2, h - 2);
        a.fillRect(0, opening, 12, 3);
        a.fillRect(w - 12, opening, 12, 3);

        int baseline = lower ? h - 12 : 22;
        a.setFont(font(w < 145 ? 12 : 14, true));
        a.drawString(status.slot().id(), 8, baseline);
        String caption = moving ? (status.isOccupied() ? "Giriş" : "Çıkış") : status.slot().size().label();
        a.setFont(font(w < 150 ? 10 : 12, moving));
        a.drawString(caption, w - 7 - a.getFontMetrics().stringWidth(caption), baseline);
        a.setColor(indicator);
        a.fillOval(9, lower ? h - 39 : 29, 8, 8);
        int mid = w / 2;
        int y = ParkingMotion.parkedY(h, lower);
        int textY = lower ? 14 : h - 14;
        if (!moving && status.isOccupied()) {
            var vehicle = status.activeSession().vehicle();
            vehicle(a, new ParkingMotion(mid, y, lower ? Math.PI / 2 : -Math.PI / 2), h, vehicle);
            plate(a, mid, textY, vehicle.plate());
        } else if (!moving) {
            a.setFont(font(34, true));
            a.setColor(new Color(255, 255, 255, 145));
            centered(a, "P", mid, y + 11);
            a.setColor(new Color(0x88F6CD));
            a.setFont(font(13, true));
            centered(a, "BOŞ", mid, textY + 4);
        }
        a.dispose();
    }

    static void road(Graphics g, int width, int height) {
        Graphics2D a = smooth(g);
        int top = ParkingMotion.bayHeight(height);
        int lane = height - 2 * top;
        a.setPaint(ASPHALT);
        a.fillRect(0, top, width, lane);
        a.setColor(new Color(0, 0, 0, 55));
        a.fillRect(0, top, width, lane);
        a.setColor(YELLOW);
        int y = height / 2;
        for (int i = 0; i < 5; i++) {
            int mid = (2 * i + 1) * width / 10;
            for (int x = 28; x < width / 10 - 10; x += 27) {
                a.fillRect(mid + x, y - 1, 12, 2);
                a.fillRect(mid - x - 12, y - 1, 12, 2);
            }
            a.fillPolygon(new int[]{mid-16,mid+4,mid+4,mid+17,mid+4,mid+4,mid-16},
                    new int[]{y-2,y-2,y-6,y,y+6,y+2,y+2}, 7);
        }
        a.dispose();
    }

    static void vehicle(Graphics g, ParkingMotion pose, int height, Vehicle vehicle) {
        Graphics2D a = smooth(g);
        a.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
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
        a.fillRoundRect(x - width/2, y - 11, width, 22, 5, 5);
        a.setColor(BLUE);
        a.fillRoundRect(x - width/2, y - 11, 6, 22, 4, 4);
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
        int back = switch (size) { case SMALL -> 10; case STANDARD -> 22; case LARGE -> 14; };
        Path2D shell = new Path2D.Double();
        shell.moveTo(4, 10);
        shell.curveTo(8, 2, 23, 4, 40, 4);
        shell.lineTo(94, 4);
        shell.curveTo(116, 5, 119, 10, 119, 28);
        shell.curveTo(119, 46, 116, 51, 94, 52);
        shell.lineTo(40, 52);
        shell.curveTo(23, 52, 8, 54, 4, 46);
        shell.curveTo(0, 41, 0, 15, 4, 10);
        shell.closePath();
        // Tekerleklerin altında dar, dışa doğru yumuşayan temas gölgesi.
        a.setPaint(new RadialGradientPaint(60, 29, 68, new float[]{0f, .75f, 1f},
                new Color[]{new Color(0,0,0,110), new Color(0,0,0,65), new Color(0,0,0,0)}));
        a.fillOval(-6, -4, 134, 66);
        a.setColor(new Color(0,0,0,40));
        for (int blur = 7; blur >= 1; blur -= 2) {
            a.fillRoundRect(1-blur/2, 6-blur/2, 118+blur, 48+blur, 20, 20);
        }
        a.setColor(new Color(0x10151E));
        for (int i : new int[]{14, 88}) {
            a.fillRoundRect(i, 2, 17, 52, 4, 4);
        }
        a.setPaint(new LinearGradientPaint(0, 4, 0, 52,
                new float[]{0,.08f,.18f,.43f,.76f,.92f,1},
                new Color[]{edge,body,body.brighter(),body,body,body.darker(),edge}));
        a.fill(shell);
        a.setStroke(new BasicStroke(.8f));
        a.setColor(edge);
        a.draw(shell);
        // Camları gövdeden ayıran koyu fitil ve ışık yansımaları.
        Path2D glass = new Path2D.Double();
        glass.moveTo(back + 6, 7);
        glass.lineTo(78, 7);
        glass.curveTo(96, 9, 96, 47, 78, 49);
        glass.lineTo(back + 6, 49);
        glass.curveTo(back - 3, 48, back - 3, 8, back + 6, 7);
        glass.closePath();
        a.setPaint(new GradientPaint(56, 7, new Color(0x496478), 72, 41, GLASS));
        a.fill(glass);
        a.setColor(new Color(0x101722));
        a.draw(glass);
        Graphics2D shine = (Graphics2D) a.create();
        shine.clip(glass);
        shine.setColor(new Color(225,244,255,42));
        for (int i : new int[]{back, 76, 87}) {
            shine.fillPolygon(new int[]{i,i+6,i+25,i+19},new int[]{5,5,49,49},4);
        }
        shine.dispose();
        for (int side : new int[]{1,-1}) {
            Graphics2D b = (Graphics2D) a.create();
            if (side < 0) { b.translate(0,56); b.scale(1,-1); }
            b.setColor(body);
            b.fillPolygon(new int[]{back+3,back+6,back+18,back+12},new int[]{6,6,15,15},4);
            b.fillPolygon(new int[]{69,74,86,81},new int[]{15,15,6,6},4);
            b.setColor(GLASS);
            b.fillRect(53, 6, 3, 9);
            b.fillRoundRect(75, 0, 7, 8, 4, 4);
            b.setColor(body);
            b.fillRoundRect(76, 0, 5, 7, 4, 4);
            b.setColor(new Color(255,255,255,155));
            b.drawLine(92, 11, 111, 16);
            b.drawLine(29, 5, 47, 5);
            b.drawLine(58, 5, 75, 5);
            b.setColor(edge);
            b.drawLine(95, 14, 111, 17);
            b.setColor(GLASS);
            b.fillRoundRect(109, 9, 7, 12, 5, 5);
            b.setColor(new Color(0xE5FCFF));
            b.fillPolygon(new int[]{110,114,115,112},new int[]{10,13,20,18},4);
            b.setColor(new Color(0x901024));
            b.fillRoundRect(4, 9, 6, 13, 4, 4);
            b.setColor(new Color(0xFF443D));
            b.fillRoundRect(5, 10, 3, 11, 3, 3);
            b.dispose();
        }
        a.setPaint(new GradientPaint(0, 12, body.brighter(), 0, 43, body.darker()));
        a.fillRoundRect(back+11, 13, 64-back, 30, 10, 10);
        a.setColor(new Color(255,255,255,125));
        a.drawRoundRect(back+12, 14, 62-back, 28, 9, 9);
        if (size != VehicleSize.SMALL) {
            a.setPaint(new GradientPaint(49,16,new Color(0x476074),63,38,GLASS));
            a.fill(new RoundRectangle2D.Double(49, 16, 20, 24, 5, 5));
        }
        if (size == VehicleSize.LARGE) {
            a.setColor(GLASS);
            a.setStroke(new BasicStroke(1.7f));
            a.drawLine(22, 11, 74, 11);
            a.drawLine(22, 45, 74, 45);
        }
        // Panoramik cam, metal tavan rayları ve hatchback spoyleri.
        if (size == VehicleSize.LARGE) {
            a.setPaint(new GradientPaint(28, 17, GLASS, 54, 40, new Color(0x658FA3)));
            a.fillRoundRect(29, 16, 17, 24, 5, 5);
            a.setColor(PAINT);
            a.drawLine(25, 11, 70, 11);
            a.drawLine(25, 45, 70, 45);
        } else if (size == VehicleSize.SMALL) {
            a.setColor(edge);
            a.fillRoundRect(7, 10, 6, 36, 4, 4);
            a.setColor(body.brighter());
            a.fillRoundRect(8, 11, 3, 34, 3, 3);
        }
        a.setColor(new Color(205, 242, 255, 105));
        a.fillPolygon(new int[]{76,81,89,85}, new int[]{15,15,39,39}, 4);
        a.setColor(new Color(0xFF5C56));
        a.fillRoundRect(back + 8, 22, 2, 12, 2, 2);
        a.setColor(GLASS);
        a.fillRoundRect(115,21,4,14,3,3);
        a.setColor(PAINT);
        a.fillRect(3,24,2,8);
        a.dispose();
    }
}
