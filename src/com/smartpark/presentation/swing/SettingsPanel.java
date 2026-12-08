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
import java.awt.Font;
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

    final JTextField entryFee = new JTextField(8);
    final JTextField hourlyRate = new JTextField(8);
    final JButton saveTariff = new JButton("Tarifeyi Kaydet");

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
    final JButton addFloor = new JButton("Yeni Kat Ekle");
    final JButton updateFloor = new JButton("Seçili Katı Güncelle");
    final JButton removeFloor = new JButton("Seçili Katı Sil");
    final JLabel message = new JLabel(" ");

    /** @param onChanged başarılı her değişiklikten sonra çağrılır (ana ekranı yenilemek için) */
    SettingsPanel(ParkingService service, Runnable onChanged) {
        this.service = service;
        this.onChanged = onChanged;
        setLayout(new BorderLayout(0, 10));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        add(tariffPanel(), BorderLayout.NORTH);
        add(floorsPanel(), BorderLayout.CENTER);
        message.setFont(message.getFont().deriveFont(Font.BOLD, 13f));
        message.setPreferredSize(new Dimension(560, 40));
        add(message, BorderLayout.SOUTH);

        saveTariff.addActionListener(e -> onSaveTariff());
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
            return "Tarife kaydedildi: " + t.describe() + ". İçerideki araçlar girişteki tarifeyle öder.";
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

    /** Servisteki güncel tarife ve katları forma yazar. */
    void reload() {
        HourlyTariff t = service.tariff();
        entryFee.setText(t.entryFee().toPlainString());
        hourlyRate.setText(t.hourlyRate().toPlainString());
        floorsModel.setRowCount(0);
        List<FloorStatus> status = service.floorStatus();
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
        JPanel fields = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        fields.add(new JLabel("Giriş ücreti (TL)"));
        fields.add(entryFee);
        fields.add(new JLabel("Saatlik ücret (TL)"));
        fields.add(hourlyRate);
        fields.add(saveTariff);
        JLabel note = new JLabel("Ücret = giriş ücreti + başlayan her saat × saatlik ücret (en az 1 saat). "
                + "Giriş ücreti yoksa 0 yazın. Yeni tarife yalnızca bundan sonra giren araçlara uygulanır.");
        note.setFont(note.getFont().deriveFont(Font.PLAIN, 11f));
        JPanel p = new JPanel(new GridLayout(0, 1, 0, 4));
        p.setBorder(BorderFactory.createTitledBorder("Tarife"));
        p.add(fields);
        p.add(note);
        return p;
    }

    private JPanel floorsPanel() {
        floors.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        floors.setPreferredScrollableViewportSize(new Dimension(560, 160));

        JPanel counts = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        counts.add(new JLabel("Küçük"));
        counts.add(small);
        counts.add(new JLabel("Standart"));
        counts.add(standard);
        counts.add(new JLabel("Büyük"));
        counts.add(large);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.add(addFloor);
        buttons.add(updateFloor);
        buttons.add(removeFloor);

        JLabel note = new JLabel("Yerler küçükten büyüğe numaralanır. Bir kat yalnızca içinde araç yokken "
                + "güncellenebilir veya silinebilir; yeni kat her zaman eklenebilir.");
        note.setFont(note.getFont().deriveFont(Font.PLAIN, 11f));

        JPanel south = new JPanel(new GridLayout(0, 1, 0, 4));
        south.add(counts);
        south.add(buttons);
        south.add(note);

        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setBorder(BorderFactory.createTitledBorder("Katlar ve park yerleri"));
        JScrollPane scroll = new JScrollPane(floors);
        scroll.setColumnHeaderView(floors.getTableHeader()); // başlık satırı her durumda görünsün
        p.add(scroll, BorderLayout.CENTER);
        p.add(south, BorderLayout.SOUTH);
        return p;
    }

    // --- yardımcılar ---

    private interface Action {
        String run();
    }

    private void run(Action action) {
        try {
            String ok = action.run();
            Integer keep = selectedFloor();
            reload();
            if (keep != null && service.lot().floor(keep).isPresent()) {
                selectFloor(keep);
            }
            showOk(ok);
            onChanged.run();
        } catch (ParkingException e) {
            showError(e.getMessage());
        } catch (StorageException e) {
            showError("Kayıt yapılamadı, değişiklik uygulanmadı. " + e.getMessage());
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
        return s;
    }

    private static int value(JSpinner s) {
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
        return "<html><body style='width:540px'>" + safe + "</body></html>";
    }
}
