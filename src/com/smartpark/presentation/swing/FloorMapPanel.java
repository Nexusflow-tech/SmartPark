package com.smartpark.presentation.swing;

import com.smartpark.application.FloorStatus;
import com.smartpark.application.FloorStatus.SlotStatus;
import com.smartpark.domain.ParkingSession;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static com.smartpark.presentation.swing.Theme.*;

@SuppressWarnings("serial")
final class FloorMapPanel extends JPanel {
    static final Color FREE = new Color(0x62EBBE);
    static final Color OCCUPIED = new Color(0xFF8883);
    private final Consumer<String> onOccupiedSlotClicked;
    private final Map<String, Tile> tiles = new HashMap<>();
    private final Timer timer = new Timer(16, e -> nextFrame());
    private Tile target;
    private ParkingSession moving;
    private long started;
    final JPanel tabs = panel(new GridLayout(1, 0, 6, 0));
    private static final int COLUMNS = 5;
    private List<FloorStatus> floors = List.of();
    private int selectedFloor;

    private final Supplier<LocalDateTime> now;

    FloorMapPanel(Supplier<LocalDateTime> now, Consumer<String> onOccupiedSlotClicked) {
        this.now = now;
        this.onOccupiedSlotClicked = onOccupiedSlotClicked;
        setLayout(new GridLayout(0, 1, 0, 8));
        setBackground(WHITE);
    }

    void show(List<FloorStatus> floors) {
        this.floors = floors;
        selectFloor(selectedFloor);
    }

    void selectFloor(int number) {
        stopMotion();
        removeAll();
        tiles.clear();
        FloorStatus floor = floors.stream().filter(f -> f.floorNumber() == number)
                .findFirst().orElse(floors.getFirst());
        selectedFloor = floor.floorNumber();
        tabs.removeAll();
        int page = floors.indexOf(floor) / 4 * 4;
        if (page > 0) addTab("‹ Önceki", floors.get(page - 1).floorNumber());
        for (int i = page; i < Math.min(page + 4, floors.size()); i++) {
            var f = floors.get(i);
            addTab("Kat " + f.floorNumber() + "   " + f.occupied() + "/" + f.capacity(), f.floorNumber());
        }
        if (page + 4 < floors.size()) addTab("Sonraki ›", floors.get(page + 4).floorNumber());
        tabs.revalidate();
        tabs.repaint();
        for (int start = 0; start < floor.capacity(); start += COLUMNS * 2) {
            int end = Math.min(start + 2 * COLUMNS, floor.capacity());
            add(new Aisle(floor.slots().subList(start, end)));
        }
        revalidate();
        repaint();
    }

    /** Aynı yolu paylaşan iki sıra. Her iki sıra da soldan sağa numaralanır. */
    private final class Aisle extends JPanel {
        Aisle(List<SlotStatus> slots) {
            super(null);
            setBackground(new Color(0x354052));
            setPreferredSize(new Dimension(600, 262));
            for (int i = 0; i < COLUMNS * 2; i++) {
                SlotStatus status = i < slots.size() ? slots.get(i) : null;
                Tile tile = new Tile(status, i >= COLUMNS);
                if (status != null) tiles.put(status.slot().id(), tile);
                add(tile);
            }
        }

        @Override public void doLayout() {
            int h = ParkingMotion.bayHeight(getHeight());
            for (int i = 0; i < getComponentCount(); i++) {
                int col = i % COLUMNS;
                int x = col * getWidth() / COLUMNS;
                int right = (col + 1) * getWidth() / COLUMNS;
                getComponent(i).setBounds(x, i < COLUMNS ? 0 : getHeight() - h, right - x, h);
            }
        }

        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            ParkingPlan.road(g, getWidth(), getHeight());
        }

        @Override protected void paintChildren(Graphics g) {
            super.paintChildren(g);
            if (target != null && target.getParent() == this && target.getWidth() > 0) {
                ParkingPlan.vehicle(g, route().at(elapsedMs()), target.getHeight(), moving.vehicle());
            }
        }
    }

    private void addTab(String text, int number) {
        boolean active = selectedFloor == number;
        JButton tab = button(text, active ? BLUE : BG, active ? WHITE : INK);
        tab.setBorder(BorderFactory.createEmptyBorder(5, 2, 8, 2));
        if (text.startsWith("Kat ")) {
            var floor = floors.stream().filter(f -> f.floorNumber() == number).findFirst().orElseThrow();
            tab.setBorder(new javax.swing.border.EmptyBorder(5, 2, 9, 2) {
                @Override public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
                    Graphics2D pen = smooth(g);
                    int track = w - 22;
                    pen.setColor(active ? new Color(0x1740AF) : LINE);
                    pen.fillRoundRect(x + 11, y + h - 7, track, 4, 4, 4);
                    pen.setColor(floor.occupied() == floor.capacity() ? OCCUPIED : active ? FREE : BLUE);
                    pen.fillRoundRect(x + 11, y + h - 7, track * floor.occupied() / floor.capacity(), 4, 4, 4);
                    pen.dispose();
                }
            });
            tab.setToolTipText((floor.capacity() - floor.occupied()) + " boş yer");
        }
        tab.addActionListener(e -> {
            selectFloor(number);
            scrollRectToVisible(new Rectangle(0, 0, 1, 1));
        });
        tabs.add(tab);
    }

    JPanel tileFor(String slotId) {
        return tiles.get(slotId);
    }

    /** Kayıt tamamlandıktan sonra yalnızca ekrandaki geçişi oynatır. */
    void animate(ParkingSession session) {
        int floor = session.slot().floorNumber();
        if (selectedFloor != floor) selectFloor(floor);
        Tile bay = tiles.get(session.slot().id());
        if (!isShowing() || bay == null) return;
        moving = session;
        target = bay;
        started = System.nanoTime();
        SwingUtilities.invokeLater(() -> {
            if (target != bay) return; // Arada yeni bir işlem yapılmış olabilir.
            bay.scrollRectToVisible(new Rectangle(0, -bay.getY(), bay.getWidth(), bay.getParent().getHeight()));
            started = System.nanoTime();
            timer.start();
        });
    }

    private ParkingMotion.Route route() {
        return new ParkingMotion.Route(target.getX() + target.getWidth()/2, target.getWidth(),
                target.getParent().getHeight(), target.getParent().getWidth(), moving.isActive(), target.lower);
    }

    private double elapsedMs() {
        return (System.nanoTime() - started) / 1_000_000.0;
    }

    private void nextFrame() {
        if (target == null) return;
        if (!isShowing() || elapsedMs() >= route().durationMs()) {
            stopMotion();
            repaint();
            return;
        }
        target.getParent().repaint();
    }

    private void stopMotion() {
        timer.stop();
        target = null;
        moving = null;
    }

    @Override public void removeNotify() {
        stopMotion();
        super.removeNotify();
    }

    private final class Tile extends JPanel {
        private boolean hover;

        private final SlotStatus status;

        private final boolean lower;

        Tile(SlotStatus status, boolean lower) {
            this.lower = lower;
            this.status = status;
            setOpaque(false);
            if (status == null) return;
            setBackground(status.isOccupied() ? OCCUPIED : FREE);
            getAccessibleContext().setAccessibleName(status.slot().describe() + " " + status.plate().orElse("Boş"));
            if (!status.isOccupied()) return;
            String plate = status.plate().orElseThrow();
            setFocusable(true);
            setToolTipText(plate + "  •  Çıkış için seçin");
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) { onOccupiedSlotClicked.accept(plate); }
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
            getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "select");
            getActionMap().put("select", new AbstractAction() {
                @Override public void actionPerformed(ActionEvent e) { onOccupiedSlotClicked.accept(plate); }
            });
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) {
                    scrollRectToVisible(new Rectangle(getSize()));
                    repaint();
                }
                @Override public void focusLost(FocusEvent e) { repaint(); }
            });
        }

        @Override public String getToolTipText(MouseEvent event) {
            if (status == null || !status.isOccupied()) return null;
            ParkingSession session = status.activeSession();
            Duration elapsed = Duration.between(session.entryTime(), now.get());
            String entry = session.entryTime().format(DateTimeFormatter.ofPattern("dd.MM HH:mm"));
            String detail = elapsed.isNegative() ? "Sistem saatini kontrol edin" :
                    elapsed.toHours() + " sa " + elapsed.toMinutesPart() + " dk   ·   "
                            + session.feeFor(elapsed).toPlainString() + " TL";
            return "<html><b>" + session.vehicle().plate() + "   ·   " + session.vehicle().size().label()
                    + "</b><br>Giriş " + entry + "<br>" + detail + "<br>Çıkış için seçin</html>";
        }

        @Override protected void paintComponent(Graphics g) {
            ParkingPlan.draw(g, getWidth(), getHeight(), status, getBackground(), hover || hasFocus(), target == this, lower);
        }
    }
}
