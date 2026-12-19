package com.smartpark.presentation.swing;

import com.smartpark.application.FloorStatus;
import com.smartpark.application.FloorStatus.SlotStatus;
import com.smartpark.domain.ParkingSession;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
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

    FloorMapPanel(Consumer<String> onOccupiedSlotClicked) {
        this.onOccupiedSlotClicked = onOccupiedSlotClicked;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBackground(WHITE);
    }

    void show(List<FloorStatus> floors) {
        stopMotion();
        removeAll();
        tiles.clear();
        for (FloorStatus floor : floors) {
            JPanel group = panel(new BorderLayout(0, 5));
            group.setBorder(new EmptyBorder(7, 0, 3, 5));
            JPanel head = panel(new BorderLayout());
            head.add(label("Kat " + floor.floorNumber(), 16, INK, true), BorderLayout.WEST);
            head.add(label(floor.occupied() + " / " + floor.capacity() + " dolu", 13, MUTED, true), BorderLayout.EAST);
            group.add(head, BorderLayout.NORTH);
            int cols = 4;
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
            for (SlotStatus status : floor.slots()) {
                JPanel tile = new Tile(status);
                tiles.put(status.slot().id(), tile);
                row.add(tile);
            }
            while (row.getComponentCount() % cols != 0) row.add(new Tile(null));
            group.add(row, BorderLayout.CENTER);
            group.setMaximumSize(new Dimension(Integer.MAX_VALUE, group.getPreferredSize().height + 54));
            add(group);
        }
        revalidate();
        repaint();
    }

    JPanel tileFor(String slotId) {
        return tiles.get(slotId);
    }

    /** Kayıt tamamlandıktan sonra yalnızca ekrandaki geçişi oynatır. */
    void animate(ParkingSession session) {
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

    private long elapsedMs() {
        return (System.nanoTime() - started) / 1_000_000;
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
            setPreferredSize(new Dimension(144, 138));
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
