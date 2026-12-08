package com.smartpark.presentation.swing;

import com.smartpark.infrastructure.ManualClock;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.FlowLayout;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Yalnızca {@code --demo} modunda görünür: sunumda ücret hesabını göstermek için
 * saati elle ileri alır. Gerçek kullanımda sistem saati kullanılır ve bu çubuk yoktur.
 */
@SuppressWarnings("serial") // Swing paneli; serileştirilmez
final class DemoClockBar extends JPanel {

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final ManualClock clock;
    private final JLabel now = new JLabel();

    DemoClockBar(ManualClock clock) {
        super(new FlowLayout(FlowLayout.LEFT));
        this.clock = clock;
        add(new JLabel("DEMO saati:"));
        add(now);
        add(button("+15 dk", Duration.ofMinutes(15)));
        add(button("+1 saat", Duration.ofHours(1)));
        update();
    }

    private JButton button(String text, Duration step) {
        JButton b = new JButton(text);
        b.addActionListener(e -> {
            clock.advance(step);
            update();
        });
        return b;
    }

    private void update() {
        now.setText(FORMAT.format(LocalDateTime.now(clock)));
    }
}
