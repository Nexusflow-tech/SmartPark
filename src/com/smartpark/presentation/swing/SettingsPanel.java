package com.smartpark.presentation.swing;

import com.smartpark.application.FloorStatus;
import com.smartpark.application.ParkingService;
import com.smartpark.application.StorageException;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingException;
import com.smartpark.domain.ParkingFloor;
import com.smartpark.domain.VehicleSize;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Color;
import static com.smartpark.presentation.swing.Theme.*;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.util.List;

/**
 * Görevlinin kat/yer yerleşimini ve tarifeyi değiştirdiği ekran. Kuralların hepsi {@link ParkingService}
 * içindedir (dolu kat değiştirilemez, yeni tarife yalnızca yeni girişlere uygulanır); bu panel yalnızca girdiyi
 * toplar, servisi çağırır ve sonucu gösterir.
 *
 * <p>Pencere ({@code JDialog}) yerine panel olarak yazıldı: böylece testlerde pencere açmadan kullanılabilir.</p>
 */
@SuppressWarnings("serial") // Swing paneli; serileştirilmez
final class SettingsPanel extends JPanel {

    private static final String[] COLUMNS = {"Kat", "Küçük", "Standart", "Büyük", "Toplam yer", "Dolu"};

    private final ParkingService service;
    private final Runnable onChanged;

    private final JLabel capacity = label("", 14, BLUE, true);
    final JTextField entryFee = field("0.00 TL");
    final JTextField hourlyRate = field("0.00 TL");
    final JButton saveTariff = button("Tarifeyi Kaydet", BLUE, WHITE);
    final JButton preset = button("Otopark tarifesini doldur", BG, BLUE);
    private final JLabel currentPrice = label("", 13, MUTED, true);

    final DefaultTableModel floorsModel = new DefaultTableModel(COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    final JTable floors = new JTable(floorsModel);
    final JSpinner small = counter();
    final JSpinner standard = counter();
    final JSpinner large = counter();
    final JButton addFloor = button("Yeni Kat Ekle", BLUE, WHITE);
    final JButton updateFloor = button("Seçili Katı Güncelle", INK, WHITE);
    final JButton removeFloor = button("Seçili Katı Sil", new Color(0xFFF0F2), RED);
    final JLabel message = new JLabel(" ");

    /** @param onChanged başarılı her değişiklikten sonra çağrılır (ana ekranı yenilemek için) */
    SettingsPanel(ParkingService service, Runnable onChanged) {
        this.service = service;
        this.onChanged = onChanged;
        setLayout(new BorderLayout(0, 10));
        setBackground(BG);
        setBorder(BorderFactory.createEmptyBorder(16, 16, 10, 16));
        add(tariffPanel(), BorderLayout.NORTH);
        add(floorsPanel(), BorderLayout.CENTER);
        message.setFont(font(13, true));
        message.setForeground(MUTED);
        message.setText("Yer sayılarını düzenlemek için tablodan bir kat seçin.");
        message.setPreferredSize(new Dimension(560, 40));
        add(message, BorderLayout.SOUTH);

        saveTariff.addActionListener(e -> onSaveTariff());
        preset.addActionListener(e -> {
            fillTariff(HourlyTariff.parkingDefault());
            message.setForeground(INK);
            message.setText("Yeni girişlere uygulamak için Tarifeyi Kaydet düğmesine basın.");
        });
        addFloor.addActionListener(e -> onAddFloor());
        updateFloor.addActionListener(e -> onUpdateFloor());
        removeFloor.addActionListener(e -> onRemoveFloor());
        floors.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                fillCountsFromSelection();
            }
        });
        reload();
    }

    // --- olaylar ---

    void onSaveTariff() {
        run(() -> {
            HourlyTariff t = service.changeTariff(money(entryFee.getText(), "Giriş ücreti"),
                    money(hourlyRate.getText(), "Saatlik ücret"));
            return "Tarife kaydedildi. " + t.priceSummary() + ". İçerideki araçlar girişteki tarifeyle öder.";
        });
    }

    void onAddFloor() {
        run(() -> {
            ParkingFloor f = service.addFloor(value(small), value(standard), value(large));
            return "Kat " + f.number() + " eklendi: " + summary(f) + ".";
        });
    }

    void onUpdateFloor() {
        Integer number = selectedFloor();
        if (number == null) {
            showError("Önce tablodan bir kat seçin.");
            return;
        }
        run(() -> {
            ParkingFloor f = service.updateFloor(number, value(small), value(standard), value(large));
            return "Kat " + f.number() + " güncellendi: " + summary(f) + ".";
        });
    }

    void onRemoveFloor() {
        Integer number = selectedFloor();
        if (number == null) {
            showError("Önce tablodan bir kat seçin.");
            return;
        }
        run(() -> {
            service.removeFloor(number);
            return "Kat " + number + " silindi. Diğer katların numaraları değişmedi.";
        });
    }

    private void fillTariff(HourlyTariff t) {
        entryFee.setText(t.entryFee().toPlainString());
        hourlyRate.setText(t.hourlyRate().toPlainString());
    }

    /** Servisteki güncel tarife ve katları forma yazar. */
    void reload() {
        fillTariff(service.tariff());
        currentPrice.setText("Geçerli tarife   •   " + service.tariff().priceSummary());
        List<FloorStatus> status = service.floorStatus();
        capacity.setText(status.size() + " kat   •   " + status.stream().mapToInt(FloorStatus::capacity).sum()
                + " park yeri");
        floorsModel.setRowCount(0);
        for (ParkingFloor f : service.lot().floors()) {
            int occupied = status.stream().filter(s -> s.floorNumber() == f.number())
                    .mapToInt(FloorStatus::occupied).sum();
            floorsModel.addRow(new Object[]{f.number(), f.count(VehicleSize.SMALL), f.count(VehicleSize.STANDARD),
                    f.count(VehicleSize.LARGE), f.slots().size(), occupied});
        }
    }

    /** Testler için: tablodaki satırı seçer. */
    void selectFloor(int number) {
        for (int row = 0; row < floorsModel.getRowCount(); row++) {
            if (((Integer) floorsModel.getValueAt(row, 0)) == number) {
                floors.setRowSelectionInterval(row, row);
                return;
            }
        }
        throw new IllegalArgumentException("Kat " + number + " tabloda yok");
    }

    // --- yerleşim ---

    private JPanel tariffPanel() {
        JPanel fields = panel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        fields.add(label("Giriş ücreti (TL)", 13, INK, true));
        fields.add(entryFee);
        fields.add(label("Saatlik ücret (TL)", 13, INK, true));
        fields.add(hourlyRate);
        fields.add(saveTariff);
        JPanel p = card(new BorderLayout(0, 10), 16);
        JLabel title = label("Ücret tarifesi", 18, INK, true);
        title.setIcon(new Glyph(Symbol.HISTORY, BLUE, 20));
        title.setIconTextGap(9);
        JPanel heading = panel(new BorderLayout());
        heading.add(title);
        heading.add(preset, BorderLayout.EAST);
        preset.setToolTipText(HourlyTariff.parkingDefault().priceSummary());
        p.add(heading, BorderLayout.NORTH);
        p.add(fields);
        JPanel notes = panel(new GridLayout(2, 1, 0, 5));
        currentPrice.setOpaque(true);
        currentPrice.setBackground(new Color(0xEAF8F2));
        currentPrice.setForeground(GREEN);
        currentPrice.setBorder(BorderFactory.createEmptyBorder(5, 9, 5, 9));
        notes.add(currentPrice);
        notes.add(label("İlk saat, giriş ücreti ile saatlik ücretin toplamıdır. Değişiklik yalnızca yeni girişlere uygulanır.",
                13, MUTED, false));
        p.add(notes, BorderLayout.SOUTH);
        return p;
    }

    private JPanel floorsPanel() {
        floors.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        floors.setPreferredScrollableViewportSize(new Dimension(690, 122));
        floors.setRowHeight(35);
        floors.setFont(font(14, false));
        floors.setForeground(INK);
        floors.setShowVerticalLines(false);
        floors.setGridColor(LINE);
        floors.setSelectionBackground(new Color(0xE9F0FF));
        floors.setSelectionForeground(BLUE);
        var centered = new javax.swing.table.DefaultTableCellRenderer();
        centered.setHorizontalAlignment(JLabel.CENTER);
        floors.setDefaultRenderer(Object.class, centered);
        floors.getColumnModel().getColumn(5).setCellRenderer(new javax.swing.table.DefaultTableCellRenderer() {
            @Override public java.awt.Component getTableCellRendererComponent(JTable table, Object value,
                    boolean selected, boolean focus, int row, int column) {
                super.getTableCellRendererComponent(table, value, selected, focus, row, column);
                int total = (Integer) table.getValueAt(row, 4);
                int busy = (Integer) value;
                setHorizontalAlignment(CENTER);
                setText(busy + " / " + total);
                setFont(font(14, true));
                setForeground(busy == total ? RED : busy == 0 ? GREEN : BLUE);
                if (!selected) setBackground(busy == total ? new Color(0xFFF0F2)
                        : busy == 0 ? new Color(0xEAF8F2) : new Color(0xEDF3FF));
                return this;
            }
        });
        var header = new javax.swing.table.DefaultTableCellRenderer();
        header.setBackground(INK);
        header.setForeground(WHITE);
        header.setHorizontalAlignment(JLabel.CENTER);
        header.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        floors.getTableHeader().setFont(font(13, true));
        floors.getTableHeader().setDefaultRenderer(header);
        floors.getTableHeader().setReorderingAllowed(false);

        JPanel counts = panel(new FlowLayout(FlowLayout.LEFT, 9, 0));
        counts.add(label("Küçük", 13, INK, true));
        counts.add(small);
        counts.add(label("Standart", 13, INK, true));
        counts.add(standard);
        counts.add(label("Büyük", 13, INK, true));
        counts.add(large);

        JPanel buttons = panel(new GridLayout(1, 3, 10, 0));
        buttons.add(addFloor);
        buttons.add(updateFloor);
        buttons.add(removeFloor);

        JPanel south = panel(new BorderLayout(0, 12));
        south.add(counts, BorderLayout.NORTH);
        south.add(buttons);
        south.add(label("Yalnızca boş katlar güncellenebilir veya silinebilir. Yeni kat eklemek için yer sayılarını girin.",
                13, MUTED, false), BorderLayout.SOUTH);

        JPanel p = card(new BorderLayout(0, 12), 16);
        JLabel title = label("Katlar ve park yerleri", 18, INK, true);
        title.setIcon(new Glyph(Symbol.LAYERS, BLUE, 21));
        title.setIconTextGap(9);
        JPanel heading = panel(new BorderLayout());
        heading.add(title);
        heading.add(capacity, BorderLayout.EAST);
        p.add(heading, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(floors);
        scroll.setBorder(BorderFactory.createLineBorder(LINE));
        scroll.getViewport().setBackground(WHITE);
        scroll.setColumnHeaderView(floors.getTableHeader());
        p.add(scroll, BorderLayout.CENTER);
        p.add(south, BorderLayout.SOUTH);
        return p;
    }

    // --- yardımcılar ---

    private interface Action {
        String run();
    }

    private void run(Action action) {
        String ok;
        try {
            ok = action.run();
        } catch (ParkingException e) {
            showError(e.getMessage());
            return;
        } catch (StorageException e) {
            showError("Kayıt yapılamadı, değişiklik uygulanmadı. " + e.getMessage());
            return;
        }
        try {
            Integer keep = selectedFloor();
            reload();
            if (keep != null && service.lot().floor(keep).isPresent()) {
                selectFloor(keep);
            }
            showOk(ok);
            onChanged.run();
        } catch (StorageException e) {
            message.setForeground(RED);
            message.setText(html("Değişiklik kaydedildi. Ekran yenilenemedi. " + e.getMessage()));
        }
    }

    private void fillCountsFromSelection() {
        Integer number = selectedFloor();
        if (number == null) {
            return;
        }
        service.lot().floor(number).ifPresent(f -> {
            small.setValue(f.count(VehicleSize.SMALL));
            standard.setValue(f.count(VehicleSize.STANDARD));
            large.setValue(f.count(VehicleSize.LARGE));
        });
    }

    private Integer selectedFloor() {
        int row = floors.getSelectedRow();
        return row < 0 ? null : (Integer) floorsModel.getValueAt(row, 0);
    }

    /** "10", "10.5" ve Türkçe yazımla "10,50" kabul edilir. */
    static BigDecimal money(String text, String what) {
        String t = text == null ? "" : text.trim().replace(',', '.');
        if (t.isEmpty()) {
            throw new ParkingException(ParkingException.Reason.INVALID_INPUT, what + " boş bırakılamaz (yoksa 0 yazın).");
        }
        try {
            return new BigDecimal(t);
        } catch (NumberFormatException e) {
            throw new ParkingException(ParkingException.Reason.INVALID_INPUT,
                    what + " bir tutar olmalıdır (örn. 25 veya 12,50): \"" + text.trim() + "\"");
        }
    }

    private static JSpinner counter() {
        JSpinner s = new JSpinner(new SpinnerNumberModel(0, 0, ParkingFloor.MAX_SLOTS, 1));
        ((JSpinner.DefaultEditor) s.getEditor()).getTextField().setColumns(4);
        s.setFont(font(15, true));
        s.setPreferredSize(new Dimension(105, 32));
        s.setBorder(BorderFactory.createLineBorder(LINE));
        return s;
    }

    private static int value(JSpinner s) {
        try {
            s.commitEdit();
        } catch (java.text.ParseException e) {
            throw new ParkingException(ParkingException.Reason.INVALID_INPUT, "Geçerli bir yer sayısı girin.");
        }
        return (Integer) s.getValue();
    }

    private static String summary(ParkingFloor f) {
        return f.slots().size() + " yer (" + f.count(VehicleSize.SMALL) + " Küçük, " + f.count(VehicleSize.STANDARD)
                + " Standart, " + f.count(VehicleSize.LARGE) + " Büyük)";
    }

    private void showOk(String text) {
        message.setForeground(ParkingDeskPanel.OK_COLOR);
        message.setText(html(text));
    }

    private void showError(String text) {
        message.setForeground(ParkingDeskPanel.ERROR_COLOR);
        message.setText(html("Yapılamadı: " + text));
    }

    private static String html(String text) {
        String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<html><body style='width:510px'>" + safe + "</body></html>";
    }
}
