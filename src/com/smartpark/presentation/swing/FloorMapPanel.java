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

import static com.smartpark.presentation.swing.Theme.*;

@SuppressWarnings("serial")
final class FloorMapPanel extends JPanel {
    static final Color FREE = new Color(0x62EBBE);
    static final Color OCCUPIED = new Color(0xFF8883);
    private final Consumer<String> onOccupiedSlotClicked;
    private final Map<String, JPanel> tiles = new HashMap<>();
    private final Timer timer = new Timer(16, e -> nextFrame());
    private JPanel target;
    private ParkingSession moving;
    private long started;
    final JPanel tabs = panel(new GridLayout(1, 0, 6, 0));
    final JPanel rows = panel(new FlowLayout(FlowLayout.CENTER, 5, 0));
    private static final int COLUMNS = 5;
    private int firstSlot;
    private List<FloorStatus> floors = List.of();
    private int selectedFloor;

    FloorMapPanel(Consumer<String> onOccupiedSlotClicked) {
        this.onOccupiedSlotClicked = onOccupiedSlotClicked;
        setLayout(new BorderLayout());
        setBackground(WHITE);
    }

    void show(List<FloorStatus> floors) {
        this.floors = floors;
        selectFloor(selectedFloor);
    }

    void selectFloor(int number) {
        selectFloor(number, 0);
    }

    private void selectFloor(int number, int start) {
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
        rows.removeAll();
        boolean twoRows = floor.capacity() > COLUMNS && floor.capacity() <= 2 * COLUMNS;
        firstSlot = twoRows ? start : 0;
        if (twoRows) {
            addRowButton(floor, 0, COLUMNS);
            addRowButton(floor, COLUMNS, floor.capacity());
        }
        rows.revalidate();
        rows.repaint();
        int cols = Math.min(COLUMNS, floor.capacity());
        JPanel row = new JPanel(new GridLayout(0, cols, 0, 0)) {
            @Override protected void paintChildren(Graphics g) {
                super.paintChildren(g);
                // Araç kutucuk sınırlarını aşar, bu yüzden tüm sıranın üstüne çizilir.
                if (target != null && target.getParent() == this && target.getWidth() > 0) {
                    Graphics layer = g.create(0, target.getY(), getWidth(), target.getHeight());
                    ParkingPlan.vehicle(layer, route().at(elapsedMs()), target.getHeight(), moving.vehicle());
                    layer.dispose();
                }
            }
        };
        row.setBackground(new Color(0x354052));
        int end = twoRows ? Math.min(firstSlot + COLUMNS, floor.capacity()) : floor.capacity();
        for (SlotStatus status : floor.slots().subList(firstSlot, end)) {
            JPanel tile = new Tile(status);
            tiles.put(status.slot().id(), tile);
            row.add(tile);
        }
        while (row.getComponentCount() % cols != 0) row.add(new Tile(null));
        add(row);
        revalidate();
        repaint();
    }

    private void addRowButton(FloorStatus floor, int start, int end) {
        long occupied = floor.slots().subList(start, end).stream().filter(SlotStatus::isOccupied).count();
        String text = String.format("%02d–%02d   ·   %d/%d", start + 1, end, occupied, end - start);
        JButton b = button(text, start == firstSlot ? INK : BG, start == firstSlot ? WHITE : MUTED);
        b.setToolTipText("Yer numaraları ve doluluk");
        b.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        b.addActionListener(e -> selectFloor(floor.floorNumber(), start));
        rows.add(b);
    }

    private void addTab(String text, int number) {
        boolean active = selectedFloor == number;
        JButton tab = button(text, active ? BLUE : BG, active ? WHITE : INK);
        tab.setBorder(BorderFactory.createEmptyBorder(6, 2, 6, 2));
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
        if (selectedFloor != floor || !tiles.containsKey(session.slot().id())) {
            selectFloor(floor, session.slot().number() > COLUMNS ? COLUMNS : 0);
        }
        JPanel bay = tileFor(session.slot().id());
        if (!isShowing() || bay == null) return;
        moving = session;
        target = bay;
        started = System.nanoTime();
        SwingUtilities.invokeLater(() -> {
            if (target != bay) return; // Arada yeni bir işlem yapılmış olabilir.
            bay.scrollRectToVisible(new Rectangle(bay.getSize()));
            started = System.nanoTime();
            timer.start();
        });
    }

    private ParkingMotion.Route route() {
        return new ParkingMotion.Route(target.getX() + target.getWidth()/2, target.getWidth(),
                target.getHeight(), target.getParent().getWidth(), moving.isActive());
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
        Container row = target.getParent();
        row.repaint(0, target.getY(), row.getWidth(), target.getHeight());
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

        Tile(SlotStatus status) {
            this.status = status;
            setOpaque(false);
            setPreferredSize(new Dimension(120, 298));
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

        @Override protected void paintComponent(Graphics g) {
            ParkingPlan.draw(g, getWidth(), getHeight(), status, getBackground(), hover || hasFocus(), target == this);
        }
    }
}
