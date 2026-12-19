package com.smartpark.presentation.swing;

import com.smartpark.application.EntryResult;
import com.smartpark.application.ExitResult;
import com.smartpark.application.FloorStatus;
import com.smartpark.application.ParkingService;
import com.smartpark.application.StorageException;
import com.smartpark.domain.HourlyTariff;
import com.smartpark.domain.ParkingException;
import com.smartpark.domain.VehicleSize;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import static com.smartpark.presentation.swing.Theme.*;
import java.time.Duration;
import java.time.format.DateTimeFormatter;

/**
 * Görevli ekranı: giriş formu, çıkış formu, işlem mesajı, kat görünümü ve doluluk.
 * Tüm iş kuralları {@link ParkingService} içindedir; bu sınıf yalnızca girdiyi toplar,
 * servisi çağırır ve sonucu gösterir.
 */
@SuppressWarnings("serial") // Swing paneli; serileştirilmez
public final class ParkingDeskPanel extends JPanel implements Scrollable {

    static final Color OK_COLOR = new Color(0x1B6E2B);
    static final Color ERROR_COLOR = new Color(0xB00020);
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final ParkingService service;
    private final String storageDescription;

    final JTextField entryPlate = field("Örn. 34 ABC 123");
    final SizeSelector entrySize = new SizeSelector();
    final JButton entryButton = button("Giriş Yap", BLUE, WHITE);
    final JTextField exitPlate = field("Örn. 34 ABC 123");
    final JButton exitButton = button("Çıkış Yap", INK, WHITE);
    final JLabel message = new JLabel(" ");
    final JLabel occupancy = new JLabel();
    final JLabel tariffInfo = new JLabel();
    final JButton settingsButton = button("Kat ve Tarife Ayarları", new Color(0x304564), WHITE);
    final DefaultListModel<String> log = new DefaultListModel<>();
    final FloorMapPanel floorMap;

    public ParkingDeskPanel(ParkingService service) {
        this(service, "Bellek (uygulama kapanınca kayıtlar silinir)");
    }

    public ParkingDeskPanel(ParkingService service, String storageDescription) {
        this.service = service;
        this.storageDescription = storageDescription;
        this.floorMap = new FloorMapPanel(service::now, plate -> {
            exitPlate.setText(plate);
            exitPlate.requestFocusInWindow();
        });

        setLayout(new BorderLayout());
        setBackground(BG);
        add(header(), BorderLayout.NORTH);
        body = panel(new BorderLayout(16, 14));
        body.setBorder(new EmptyBorder(16, 22, 9, 22));
        body.add(summary(), BorderLayout.NORTH);
        body.add(forms(), BorderLayout.WEST);
        body.add(map());
        body.add(footer(), BorderLayout.SOUTH);
        add(body);
        setPreferredSize(new Dimension(1260, 796));

        entryButton.addActionListener(e -> onEntry());
        entryPlate.addActionListener(e -> onEntry()); // Enter tuşu
        exitButton.addActionListener(e -> onExit());
        exitPlate.addActionListener(e -> onExit());
        settingsButton.addActionListener(e -> openSettings());

        refresh();
    }

    private final JPanel body;
    private final JLabel mapHeading = heading("Kat görünümü", Symbol.LAYERS);
    private final JLabel time = label("", 15, WHITE, true);
    private final JLabel amount = label("", 20, GREEN, true);
    private final Timer ticker = new Timer(1000, e -> updateTime());
    private final java.util.Map<JPanel, Integer> padding = new java.util.LinkedHashMap<>();
    private boolean compact;

    private JPanel adaptiveCard(BorderLayout layout, int pad) {
        JPanel p = card(layout, pad);
        padding.put(p, pad);
        return p;
    }

    @Override public void doLayout() {
        boolean small = getHeight() < 790;
        if (small != compact) {
            compact = small;
            padding.forEach((p, normal) -> {
                int pad = small ? 6 : normal;
                p.setBorder(new EmptyBorder(pad, pad, pad, pad));
                if (normal == 17) ((BorderLayout) p.getLayout()).setVgap(small ? 4 : 12);
            });
            mapHeading.getParent().setVisible(!small);
            ((JPanel) tools.getParent()).setBorder(new EmptyBorder(small ? 5 : 13, 18, small ? 5 : 13, 8));
            body.setBorder(small ? new EmptyBorder(7, 10, 4, 10) : new EmptyBorder(16, 22, 9, 22));
            ((BorderLayout) body.getLayout()).setVgap(small ? 7 : 14);
        }
        super.doLayout();
    }

    private void updateTime() {
        time.setText(service.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy   HH:mm:ss")));
    }

    @Override public void addNotify() {
        super.addNotify();
        updateTime();
        if (time.isVisible()) ticker.start();
    }

    @Override public void removeNotify() {
        ticker.stop();
        super.removeNotify();
    }

    public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) { return 24; }
    public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) {
        return orientation == SwingConstants.VERTICAL ? r.height : r.width;
    }
    public boolean getScrollableTracksViewportWidth() { return getParent() != null && getParent().getWidth() >= 1000; }
    public boolean getScrollableTracksViewportHeight() { return getParent() != null && getParent().getHeight() >= 640; }

    // --- olaylar ---

    void onEntry() {
        try {
            EntryResult r = service.checkIn(entryPlate.getText(), entrySize.getSelectedItem());
            showOk("GİRİŞ  " + r.session().vehicle().plate() + "  →  " + r.slot().describe());
            log(HHMM.format(r.session().entryTime()) + "  GİRİŞ  " + r.session().vehicle().plate()
                    + " → " + r.slot().id());
            entryPlate.setText("");
            refreshAfterSave(r.session());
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
            String extra = r.billedHours() > 1 ? " + " + (r.billedHours() - 1)
                    + " ek saat × " + t.hourlyRate().toPlainString() + " TL" : "";
            if (r.session().surcharge().signum() > 0) {
                extra += " + büyük araç " + r.session().surcharge().toPlainString() + " TL";
            }
            showOk("ÇIKIŞ  " + r.session().vehicle().plate() + "  ←  " + r.session().slot().describe()
                    + "   |   süre " + duration(r.parkedTime()) + ", " + r.billedHours() + " saat · "
                    + (extra.isEmpty() ? "" : "İlk saat " + t.firstHour().toPlainString() + " TL" + extra + " = ")
                    + r.fee().toPlainString() + " TL");
            amount.setText("Toplam   " + r.fee().toPlainString() + " TL");
            log(HHMM.format(r.session().exitTime()) + "  ÇIKIŞ  " + r.session().vehicle().plate()
                    + " ← " + r.session().slot().id() + "  " + r.fee().toPlainString() + " TL");
            exitPlate.setText("");
            refreshAfterSave(r.session());
        } catch (ParkingException e) {
            showError(e.getMessage());
            exitPlate.selectAll();
        } catch (StorageException e) {
            showError("Kayıt yapılamadı, işlem gerçekleşmedi. " + e.getMessage());
        }
        exitPlate.requestFocusInWindow();
    }

    private void refreshAfterSave(com.smartpark.domain.ParkingSession session) {
        try {
            refresh();
            floorMap.animate(session);
        } catch (StorageException e) {
            resultTitle.setIcon(new Glyph(Symbol.ALERT, RED, 21));
            message.setForeground(ERROR_COLOR);
            message.setText(html("İşlem kaydedildi. Ekran yenilenemedi. İşlemi tekrarlamayın. " + e.getMessage()));
        }
    }

    /** Doluluk ve kat görünümünü servisteki güncel durumdan yeniden çizer. */
    void refresh() {
        updateTime();
        var floors = service.floorStatus();
        int total = floors.stream().mapToInt(FloorStatus::capacity).sum();
        int busy = floors.stream().mapToInt(FloorStatus::occupied).sum();
        capacity.setText(String.valueOf(total));
        available.setText(String.valueOf(total - busy));
        taken.setText(String.valueOf(busy));
        var format = java.text.NumberFormat.getPercentInstance(java.util.Locale.forLanguageTag("tr-TR"));
        format.setMaximumFractionDigits(2);
        percent.setText(format.format((double) busy / total));
        occupancy.setText("Toplam " + busy + "/" + total + " dolu");
        tariffInfo.setText(service.allocationStrategy().name() + "     •     "
                + service.tariff().priceSummary());
        tariffInfo.setToolTipText(tariffInfo.getText());
        floorMap.show(floors);
    }

    // --- yerleşim ---

    final JLabel capacity = label("", 26, INK, true);
    final JLabel available = label("", 26, GREEN, true);
    final JLabel taken = label("", 26, RED, true);
    final JLabel percent = label("", 26, BLUE, true);
    private final JPanel tools = panel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
    private final JLabel resultTitle = heading("İşlem sonucu", Symbol.HISTORY);
    private final JList<String> logList = new JList<>(log);
    private final JScrollPane historyScroll = scrollPane(logList);
    private final JLabel emptyLog = label("Henüz işlem yapılmadı.", 13, MUTED, false);

    void addClock(DemoClockBar bar) {
        ticker.stop();
        time.setVisible(false);
        tools.add(bar, 0);
    }

    private JPanel header() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(INK);
        bar.setBorder(new EmptyBorder(13, 23, 13, 13));
        JLabel logo = label("SmartPark", 23, WHITE, true);
        logo.setIcon(new Glyph(Symbol.PARK, new Color(0x74DFFF), 34));
        logo.setIconTextGap(9);
        bar.add(logo, BorderLayout.WEST);
        settingsButton.setIcon(new Glyph(Symbol.SETTINGS, WHITE, 18));
        updateTime();
        tools.add(time);
        tools.add(settingsButton);
        bar.add(tools, BorderLayout.EAST);
        return bar;
    }

    private JPanel metric(String title, JLabel value, Symbol symbol, Color color, int tint) {
        JPanel p = adaptiveCard(new BorderLayout(14, 0), 12);
        JPanel icon = panel(new GridBagLayout());
        icon.setPreferredSize(new Dimension(55, 50));
        JLabel badge = new JLabel(new Glyph(symbol, color, 25)) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D a = smooth(g);
                a.setColor(new Color(tint));
                a.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
                a.dispose();
                super.paintComponent(g);
            }
        };
        badge.setBorder(new EmptyBorder(11, 11, 11, 11));
        icon.add(badge);
        p.add(icon, BorderLayout.WEST);
        JPanel words = panel(new BorderLayout());
        words.add(label(title, 13, MUTED, true), BorderLayout.NORTH);
        words.add(value);
        p.add(words);
        return p;
    }

    private JPanel summary() {
        JPanel p = panel(new GridLayout(1, 4, 14, 0));
        p.add(metric("Toplam kapasite", capacity, Symbol.PARK, BLUE, 0xE9F0FF));
        p.add(metric("Boş yer", available, Symbol.CHECK, GREEN, 0xDDF8EE));
        p.add(metric("Dolu yer", taken, Symbol.CAR, RED, 0xFFE7EC));
        p.add(metric("Doluluk oranı", percent, Symbol.CHART, new Color(0x7242CC), 0xF1EBFF));
        return p;
    }

    private static JLabel heading(String text, Symbol symbol) {
        JLabel l = label(text, 18, INK, true);
        l.setIcon(new Glyph(symbol, BLUE, 21));
        l.setIconTextGap(9);
        return l;
    }

    private JPanel map() {
        JPanel p = adaptiveCard(new BorderLayout(0, 12), 17);
        JPanel head = panel(new BorderLayout());
        head.add(mapHeading, BorderLayout.WEST);
        occupancy.setForeground(MUTED);
        occupancy.setFont(font(13, true));
        head.add(occupancy, BorderLayout.EAST);
        JPanel top = panel(new BorderLayout(0, 8));
        top.add(head, BorderLayout.NORTH);
        top.add(floorMap.tabs);
        p.add(top, BorderLayout.NORTH);
        JScrollPane scroll = scrollPane(floorMap);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(35);
        scroll.setPreferredSize(new Dimension(680, 300));
        p.add(scroll);
        tariffInfo.setFont(font(13, true));
        tariffInfo.setForeground(MUTED);
        p.add(tariffInfo, BorderLayout.SOUTH);
        return p;
    }

    static final class SizeSelector extends JPanel {
        private final java.util.Map<VehicleSize, JToggleButton> buttons = new java.util.EnumMap<>(VehicleSize.class);

        SizeSelector() {
            super(new GridLayout(1, 3, 5, 0));
            setOpaque(false);
            ButtonGroup group = new ButtonGroup();
            for (VehicleSize size : VehicleSize.values()) {
                JToggleButton option = new JToggleButton(size.label()) {
                    @Override protected void paintComponent(Graphics g) {
                        Graphics2D a = smooth(g);
                        boolean active = isSelected();
                        a.setColor(active || getModel().isRollover() ? new Color(0xE9F0FF) : BG);
                        a.fillRoundRect(0, 0, getWidth(), getHeight(), 11, 11);
                        a.setColor(active || hasFocus() ? BLUE : LINE);
                        a.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 11, 11);
                        a.dispose();
                        super.paintComponent(g);
                    }
                };
                option.setUI(new javax.swing.plaf.basic.BasicToggleButtonUI());
                option.setOpaque(false);
                option.setContentAreaFilled(false);
                option.setRolloverEnabled(true);
                option.setBorder(new EmptyBorder(8, 1, 8, 1));
                option.setFont(font(13, true));
                option.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                option.addItemListener(e -> option.setForeground(option.isSelected() ? BLUE : MUTED));
                option.setForeground(MUTED);
                group.add(option);
                buttons.put(size, option);
                add(option);
            }
            setSelectedItem(VehicleSize.STANDARD);
        }

        VehicleSize getSelectedItem() {
            for (var entry : buttons.entrySet()) {
                if (entry.getValue().isSelected()) return entry.getKey();
            }
            throw new IllegalStateException("Araç boyutu seçilmedi.");
        }

        void setSelectedItem(VehicleSize size) {
            buttons.get(size).setSelected(true);
        }
    }

    private JPanel forms() {
        JPanel entry = adaptiveCard(new BorderLayout(0, 12), 17);
        entry.add(heading("Araç girişi", Symbol.IN), BorderLayout.NORTH);
        JPanel fields = panel(new GridLayout(2, 1, 0, 5));
        fields.add(labeled("Plaka", entryPlate));
        fields.add(labeled("Araç boyutu", entrySize));
        entry.add(fields);
        entryButton.setIcon(new Glyph(Symbol.IN, WHITE, 17));
        entry.add(entryButton, BorderLayout.SOUTH);

        JPanel exit = adaptiveCard(new BorderLayout(0, 12), 17);
        exit.add(heading("Araç çıkışı", Symbol.OUT), BorderLayout.NORTH);
        JPanel selection = panel(new BorderLayout(0, 5));
        selection.add(labeled("Plaka", exitPlate));
        selection.add(label("Dolu bir yere tıklayarak da seçebilirsiniz.", 12, MUTED, false), BorderLayout.SOUTH);
        exit.add(selection);
        exitButton.setIcon(new Glyph(Symbol.OUT, WHITE, 17));
        exit.add(exitButton, BorderLayout.SOUTH);

        JPanel column = panel(new BorderLayout(0, 8));
        column.add(entry, BorderLayout.NORTH);
        JPanel lower = panel(new BorderLayout());
        lower.add(exit, BorderLayout.NORTH);
        column.add(lower, BorderLayout.CENTER);
        column.setPreferredSize(new Dimension(294, entry.getPreferredSize().height + exit.getPreferredSize().height + 14));
        return column;
    }

    private JPanel labeled(String text, JComponent input) {
        JPanel p = panel(new BorderLayout(0, 3));
        JLabel l = label(text, 13, MUTED, true);
        l.setLabelFor(input);
        p.add(l, BorderLayout.NORTH);
        p.add(input);
        return p;
    }

    private JPanel footer() {
        JPanel p = adaptiveCard(new BorderLayout(16, 6), 14);
        JPanel result = panel(new BorderLayout(0, 4));
        JPanel receipt = panel(new BorderLayout());
        receipt.add(resultTitle);
        receipt.add(amount, BorderLayout.EAST);
        result.add(receipt, BorderLayout.NORTH);
        message.setText("Başlamak için plaka girin veya dolu bir yer seçin.");
        message.setFont(font(14, true));
        message.setForeground(MUTED);

        JScrollPane feedback = scrollPane(message);
        feedback.getViewport().setBackground(WHITE);
        feedback.setPreferredSize(new Dimension(450, 63));
        result.add(feedback);
        p.add(result);

        JPanel history = panel(new BorderLayout(0, 4));
        history.add(heading("Son işlemler", Symbol.HISTORY), BorderLayout.NORTH);
        logList.setFont(font(13, false));
        logList.setForeground(INK);
        logList.setFixedCellHeight(21);
        historyScroll.setPreferredSize(new Dimension(338, 63));
        history.add(emptyLog);
        history.add(historyScroll, BorderLayout.EAST);
        historyScroll.setVisible(false);
        history.setPreferredSize(new Dimension(340, 86));
        p.add(history, BorderLayout.EAST);

        JLabel storage = label(storageDescription, 12, MUTED, false);
        storage.setToolTipText(storageDescription);
        JPanel bottom = panel(new BorderLayout(0, 6));
        bottom.add(p);
        bottom.add(storage, BorderLayout.SOUTH);
        return bottom;
    }

    /** Ayarlar penceresi: kapanana kadar ana ekran beklenir; her değişiklikten sonra ana ekran yenilenir. */
    private void openSettings() {
        Window owner = javax.swing.SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(owner, "SmartPark — Kat ve Tarife Ayarları", JDialog.ModalityType.APPLICATION_MODAL);
        try {
            dialog.setContentPane(new SettingsPanel(service, this::refresh));
        } catch (StorageException e) {
            dialog.dispose();
            showError("Ayarlar okunamadı. " + e.getMessage());
            return;
        }
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    // --- yardımcılar ---

    private void showOk(String text) {
        amount.setText("");
        resultTitle.setIcon(new Glyph(Symbol.CHECK, GREEN, 21));
        message.setForeground(OK_COLOR);
        message.setText(html(text));
    }

    private void showError(String text) {
        amount.setText("");
        resultTitle.setIcon(new Glyph(Symbol.ALERT, RED, 21));
        message.setForeground(ERROR_COLOR);
        message.setText(html("Yapılamadı: " + text));
    }

    private void log(String line) {
        emptyLog.setVisible(false);
        historyScroll.setVisible(true);
        log.add(0, line);
        logList.ensureIndexIsVisible(0); // en yeni üstte
    }

    /** Uzun mesajlar satır kaydırılsın diye HTML; kullanıcı girdisi kaçışlanır. */
    private static String html(String text) {
        String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<html><body style='width:365px'>" + safe + "</body></html>";
    }

    private static String duration(Duration d) {
        return d.toHours() + " sa " + d.toMinutesPart() + " dk";
    }
}
