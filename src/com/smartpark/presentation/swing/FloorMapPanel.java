package com.smartpark.presentation.swing;

import com.smartpark.application.FloorStatus;
import com.smartpark.application.FloorStatus.SlotStatus;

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
    static final Color FREE = new Color(0xECFAF5);
    static final Color OCCUPIED = new Color(0xFFF0F2);
    private final Consumer<String> onOccupiedSlotClicked;
    private final Map<String, JPanel> tiles = new HashMap<>();

    FloorMapPanel(Consumer<String> onOccupiedSlotClicked) {
        this.onOccupiedSlotClicked = onOccupiedSlotClicked;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBackground(WHITE);
    }

    void show(List<FloorStatus> floors) {
        removeAll();
        tiles.clear();
        for (FloorStatus floor : floors) {
            JPanel group = panel(new BorderLayout(0, 9));
            group.setBorder(new EmptyBorder(13, 0, 4, 5));
            JPanel head = panel(new BorderLayout());
            head.add(label("Kat " + floor.floorNumber(), 16, INK, true), BorderLayout.WEST);
            head.add(label(floor.occupied() + " / " + floor.capacity() + " dolu", 13, MUTED, true), BorderLayout.EAST);
            group.add(head, BorderLayout.NORTH);
            int cols = Math.min(4, floor.capacity());
            JPanel row = panel(new GridLayout(0, cols, 10, 10));
            for (SlotStatus status : floor.slots()) {
                JPanel tile = new Tile(status, floor.capacity() > 8);
                tiles.put(status.slot().id(), tile);
                row.add(tile);
            }
            // GridLayout son satırda kalan yerleri de aynı genişlikte tutar.
            while (row.getComponentCount() % cols != 0) row.add(panel(null));
            group.add(row, BorderLayout.CENTER);
            group.setMaximumSize(new Dimension(Integer.MAX_VALUE, group.getPreferredSize().height + 65));
            add(group);
        }
        revalidate();
        repaint();
    }

    JPanel tileFor(String slotId) {
        return tiles.get(slotId);
    }

    private final class Tile extends JPanel {
        private boolean hover;

        Tile(SlotStatus status, boolean compact) {
            super(new BorderLayout());
            boolean busy = status.isOccupied();
            setOpaque(false);
            setBackground(busy ? OCCUPIED : FREE);
            setPreferredSize(new Dimension(142, compact ? 76 : 109));
            setBorder(new EmptyBorder(7, 11, 8, 11));
            JPanel top = panel(new BorderLayout());
            top.add(label(status.slot().id(), 14, INK, true), BorderLayout.WEST);
            top.add(label(status.slot().size().label(), 12, MUTED, false), BorderLayout.EAST);
            add(top, BorderLayout.NORTH);
            Color color = busy ? RED : GREEN;
            JLabel state = label(status.plate().orElse("Boş"), busy ? 15 : 14, color, true);
            state.setHorizontalAlignment(SwingConstants.CENTER);
            state.setIcon(new Glyph(busy ? Symbol.CAR : Symbol.PARK, color, compact ? 19 : 28));
            if (!compact) {
                state.setVerticalTextPosition(SwingConstants.BOTTOM);
                state.setHorizontalTextPosition(SwingConstants.CENTER);
            }
            add(state);
            getAccessibleContext().setAccessibleName(status.slot().describe() + " " + state.getText());
            if (!busy) return;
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
                @Override public void focusGained(FocusEvent e) { repaint(); }
                @Override public void focusLost(FocusEvent e) { repaint(); }
            });
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D a = smooth(g);
            a.setColor(getBackground());
            a.fillRoundRect(1, 1, getWidth()-3, getHeight()-3, 16, 16);
            if (hover || hasFocus()) {
                a.setStroke(new BasicStroke(2));
                a.setColor(RED);
            } else if (FREE.equals(getBackground())) {
                a.setStroke(new BasicStroke(1.2f, 0, 0, 10, new float[]{5, 4}, 0));
                a.setColor(new Color(0x83CEBB));
            } else a.setColor(new Color(0xF4BAC5));
            a.drawRoundRect(1, 1, getWidth()-3, getHeight()-3, 16, 16);
            a.dispose();
        }
    }
}
