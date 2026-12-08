package com.smartpark.presentation.swing;

import com.smartpark.application.FloorStatus;
import com.smartpark.application.FloorStatus.SlotStatus;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Kat görünümü: her kat bir satır, her park yeri bir kutucuk. Dolu kutucuğa tıklamak
 * o aracın plakasını çıkış alanına yazar.
 */
@SuppressWarnings("serial") // Swing paneli; serileştirilmez
final class FloorMapPanel extends JPanel {

    static final Color FREE = new Color(0xDFF3E3);
    static final Color OCCUPIED = new Color(0xF6D5D5);

    /** Bir satırdaki en fazla kutucuk sayısı. */
    static final int COLUMNS = 8;

    private final Consumer<String> onOccupiedSlotClicked;
    private final Map<String, JPanel> tiles = new HashMap<>();

    FloorMapPanel(Consumer<String> onOccupiedSlotClicked) {
        this.onOccupiedSlotClicked = onOccupiedSlotClicked;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
    }

    /** Servisten gelen güncel durumu çizer (her başarılı işlemden sonra çağrılır). */
    void show(List<FloorStatus> floors) {
        removeAll();
        tiles.clear();
        for (FloorStatus floor : floors) {
            // Kalabalık katlarda kutucuklar alt satıra geçer (en fazla COLUMNS sütun).
            JPanel row = new JPanel(new GridLayout(0, Math.min(floor.capacity(), COLUMNS), 6, 6));
            row.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createTitledBorder("Kat " + floor.floorNumber() + "  —  "
                            + floor.occupied() + "/" + floor.capacity() + " dolu"),
                    BorderFactory.createEmptyBorder(4, 4, 4, 4)));
            for (SlotStatus status : floor.slots()) {
                JPanel tile = tile(status);
                tiles.put(status.slot().id(), tile);
                row.add(tile);
            }
            add(row);
        }
        revalidate();
        repaint();
    }

    /** Testler için: kimliği verilen yerin kutucuğu. */
    JPanel tileFor(String slotId) {
        return tiles.get(slotId);
    }

    private JPanel tile(SlotStatus status) {
        JPanel tile = new JPanel(new BorderLayout());
        tile.setPreferredSize(new Dimension(96, 58));
        tile.setBackground(status.isOccupied() ? OCCUPIED : FREE);
        tile.setBorder(BorderFactory.createLineBorder(Color.GRAY));

        JLabel id = new JLabel(status.slot().id() + "  " + status.slot().size().label(), SwingConstants.CENTER);
        JLabel content = new JLabel(status.plate().orElse("BOŞ"), SwingConstants.CENTER);
        content.setFont(content.getFont().deriveFont(Font.BOLD, 14f));
        tile.add(id, BorderLayout.NORTH);
        tile.add(content, BorderLayout.CENTER);

        if (status.isOccupied()) {
            String plate = status.plate().orElseThrow();
            tile.setToolTipText(plate + " — çıkış için tıklayın");
            tile.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            tile.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    onOccupiedSlotClicked.accept(plate);
                }
            });
        }
        return tile;
    }
}
