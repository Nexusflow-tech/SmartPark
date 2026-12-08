package com.smartpark.presentation.swing;

import com.smartpark.application.EntryResult;
import com.smartpark.application.ExitResult;
import com.smartpark.application.OccupancyReport;
import com.smartpark.application.ParkingService;
import com.smartpark.application.StorageException;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingException;
import com.smartpark.domain.VehicleSize;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.time.Duration;
import java.time.format.DateTimeFormatter;

/**
 * Görevli ekranı: giriş formu, çıkış formu, işlem mesajı, kat görünümü ve doluluk.
 * Tüm iş kuralları {@link ParkingService} içindedir; bu sınıf yalnızca girdiyi toplar,
 * servisi çağırır ve sonucu gösterir.
 */
@SuppressWarnings("serial") // Swing paneli; serileştirilmez
public final class ParkingDeskPanel extends JPanel {

    static final Color OK_COLOR = new Color(0x1B6E2B);
    static final Color ERROR_COLOR = new Color(0xB00020);
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final ParkingService service;
    private final String storageDescription;

    final JTextField entryPlate = new JTextField(10);
    final JComboBox<VehicleSize> entrySize = new JComboBox<>(VehicleSize.values());
    final JButton entryButton = new JButton("Giriş Yap");
    final JTextField exitPlate = new JTextField(10);
    final JButton exitButton = new JButton("Çıkış Yap");
    final JLabel message = new JLabel(" ");
    final JLabel occupancy = new JLabel();
    final JLabel tariffInfo = new JLabel();
    final JButton settingsButton = new JButton("Kat ve Tarife Ayarları…");
    final DefaultListModel<String> log = new DefaultListModel<>();
    final FloorMapPanel floorMap;

    public ParkingDeskPanel(ParkingService service) {
        this(service, "Bellek (uygulama kapanınca kayıtlar silinir)");
    }

    public ParkingDeskPanel(ParkingService service, String storageDescription) {
        this.service = service;
        this.storageDescription = storageDescription;
        this.floorMap = new FloorMapPanel(plate -> {
            exitPlate.setText(plate);
            exitPlate.requestFocusInWindow();
        });

        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        add(header(), BorderLayout.NORTH);
        add(forms(), BorderLayout.WEST);
        JScrollPane mapScroll = new JScrollPane(floorMap);
        mapScroll.setBorder(BorderFactory.createEmptyBorder());
        mapScroll.getVerticalScrollBar().setUnitIncrement(16);
        mapScroll.setPreferredSize(new Dimension(830, 330));
        add(mapScroll, BorderLayout.CENTER);
        add(footer(), BorderLayout.SOUTH);

        entryButton.addActionListener(e -> onEntry());
        entryPlate.addActionListener(e -> onEntry()); // Enter tuşu
        exitButton.addActionListener(e -> onExit());
        exitPlate.addActionListener(e -> onExit());
        settingsButton.addActionListener(e -> openSettings());

        refresh();
    }

    // --- olaylar ---

    void onEntry() {
        try {
            EntryResult r = service.checkIn(entryPlate.getText(), (VehicleSize) entrySize.getSelectedItem());
            showOk("GİRİŞ  " + r.session().vehicle().plate() + "  →  " + r.slot().describe());
            log(HHMM.format(r.session().entryTime()) + "  GİRİŞ  " + r.session().vehicle().plate()
                    + " → " + r.slot().id());
            entryPlate.setText("");
            refresh();
        } catch (ParkingException e) {
            showError(e.getMessage());
            entryPlate.selectAll();
        } catch (StorageException e) {
            showError("Kayıt yapılamadı, işlem gerçekleşmedi. " + e.getMessage());
        }
        entryPlate.requestFocusInWindow();
    }

    void onExit() {
        try {
            ExitResult r = service.checkOut(exitPlate.getText());
            HourlyTariff t = r.session().tariff(); // girişteki tarife
            String entryPart = t.hasEntryFee() ? "giriş " + t.entryFee().toPlainString() + " TL + " : "";
            showOk("ÇIKIŞ  " + r.session().vehicle().plate() + "  ←  " + r.session().slot().describe()
                    + "   |   süre " + duration(r.parkedTime()) + ", " + entryPart + r.billedHours() + " saat × "
                    + t.hourlyRate().toPlainString() + " TL  =  "
                    + r.fee().toPlainString() + " TL");
            log(HHMM.format(r.session().exitTime()) + "  ÇIKIŞ  " + r.session().vehicle().plate()
                    + " ← " + r.session().slot().id() + "  " + r.fee().toPlainString() + " TL");
            exitPlate.setText("");
            refresh();
        } catch (ParkingException e) {
            showError(e.getMessage());
            exitPlate.selectAll();
        } catch (StorageException e) {
            showError("Kayıt yapılamadı, işlem gerçekleşmedi. " + e.getMessage());
        }
        exitPlate.requestFocusInWindow();
    }

    /** Doluluk ve kat görünümünü servisteki güncel durumdan yeniden çizer. */
    void refresh() {
        OccupancyReport report = service.occupancy();
        String gap = "&nbsp;&nbsp;·&nbsp;&nbsp;"; // HTML art arda boşlukları birleştirir
        StringBuilder sb = new StringBuilder("Doluluk:&nbsp;&nbsp;");
        for (OccupancyReport.FloorOccupancy f : report.floors()) {
            sb.append("Kat ").append(f.floorNumber()).append(' ')
                    .append(f.occupied()).append('/').append(f.capacity()).append(gap);
        }
        sb.append("Toplam ").append(report.totalOccupied()).append('/').append(report.totalCapacity());
        occupancy.setText("<html><body style='width:800px'>" + sb + "</body></html>");
        tariffInfo.setText("Tahsis: " + service.allocationStrategy().name() + "   ·   Tarife (yeni girişler): "
                + service.tariff().describe());
        floorMap.show(service.floorStatus());
    }

    // --- yerleşim ---

    private JPanel header() {
        JPanel p = new JPanel(new GridLayout(0, 1, 0, 2));
        JLabel title = new JLabel("SmartPark — Görevli Ekranı");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));
        JLabel storage = new JLabel("Kayıt: " + storageDescription);
        storage.setFont(storage.getFont().deriveFont(Font.PLAIN, 11f));
        occupancy.setFont(occupancy.getFont().deriveFont(Font.BOLD, 14f));
        p.add(title);
        p.add(tariffInfo);
        p.add(storage);
        p.add(occupancy);
        return p;
    }

    private JPanel forms() {
        entrySize.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                setText(((VehicleSize) value).label());
                return this;
            }
        });
        entrySize.setSelectedItem(VehicleSize.STANDARD);

        JPanel entry = new JPanel(new GridLayout(0, 1, 4, 4));
        entry.setBorder(BorderFactory.createTitledBorder("Araç girişi"));
        entry.add(new JLabel("Plaka"));
        entry.add(entryPlate);
        entry.add(new JLabel("Boyut"));
        entry.add(entrySize);
        entry.add(entryButton);

        JPanel exit = new JPanel(new GridLayout(0, 1, 4, 4));
        exit.setBorder(BorderFactory.createTitledBorder("Araç çıkışı"));
        exit.add(new JLabel("Plaka (veya dolu yere tıklayın)"));
        exit.add(exitPlate);
        exit.add(exitButton);

        JPanel column = new JPanel(new BorderLayout(0, 10));
        column.add(entry, BorderLayout.NORTH);
        column.add(exit, BorderLayout.CENTER);
        column.add(settingsButton, BorderLayout.SOUTH);
        return column;
    }

    private JPanel footer() {
        message.setFont(message.getFont().deriveFont(Font.BOLD, 14f));
        message.setPreferredSize(new Dimension(700, 44));
        JList<String> logList = new JList<>(log);
        logList.setVisibleRowCount(5);
        JScrollPane scroll = new JScrollPane(logList);
        scroll.setBorder(BorderFactory.createTitledBorder("İşlem geçmişi (bu oturum)"));

        JPanel p = new JPanel(new BorderLayout(0, 6));
        JPanel msg = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        msg.add(message);
        p.add(msg, BorderLayout.NORTH);
        p.add(scroll, BorderLayout.CENTER);
        return p;
    }

    /** Ayarlar penceresi: kapanana kadar ana ekran beklenir; her değişiklikten sonra ana ekran yenilenir. */
    private void openSettings() {
        Window owner = javax.swing.SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(owner, "SmartPark — Kat ve Tarife Ayarları", JDialog.ModalityType.APPLICATION_MODAL);
        dialog.setContentPane(new SettingsPanel(service, this::refresh));
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    // --- yardımcılar ---

    private void showOk(String text) {
        message.setForeground(OK_COLOR);
        message.setText(html(text));
    }

    private void showError(String text) {
        message.setForeground(ERROR_COLOR);
        message.setText(html("Yapılamadı: " + text));
    }

    private void log(String line) {
        log.add(0, line); // en yeni üstte
    }

    /** Uzun mesajlar satır kaydırılsın diye HTML; kullanıcı girdisi kaçışlanır. */
    private static String html(String text) {
        String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<html><body style='width:680px'>" + safe + "</body></html>";
    }

    private static String duration(Duration d) {
        return d.toHours() + " sa " + d.toMinutesPart() + " dk";
    }
}
