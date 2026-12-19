package com.smartpark.presentation.swing;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;

/** Ortak görünüm ve ölçeklenebilir simgeler. */
@SuppressWarnings("serial")
final class Theme {
    static final Color BG = new Color(0xF2F5FA), INK = new Color(0x142441),
            MUTED = new Color(0x536782), BLUE = new Color(0x235CE6),
            LINE = new Color(0xDCE4EF), GREEN = new Color(0x087958),
            RED = new Color(0xBA364D), WHITE = Color.WHITE;

    private Theme() {}

    static Font font(int size, boolean bold) {
        return new Font("Segoe UI", bold ? Font.BOLD : Font.PLAIN, size);
    }

    static Graphics2D smooth(Graphics g) {
        Graphics2D a = (Graphics2D) g.create();
        a.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        return a;
    }

    static JPanel panel(LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    static JPanel card(LayoutManager layout, int pad) {
        JPanel p = new JPanel(layout) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D a = smooth(g);
                a.setColor(getBackground());
                a.fillRoundRect(0, 0, getWidth()-1, getHeight()-1, 20, 20);
                a.setColor(LINE);
                a.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 20, 20);
                a.dispose();
            }
        };
        p.setOpaque(false);
        p.setBackground(WHITE);
        p.setBorder(new EmptyBorder(pad, pad, pad, pad));
        return p;
    }

    static JLabel label(String text, int size, Color color, boolean bold) {
        JLabel l = new JLabel(text);
        l.setFont(font(size, bold));
        l.setForeground(color);
        return l;
    }

    static JButton button(String text, Color bg, Color fg) {
        JButton b = new JButton(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D a = smooth(g);
                a.setColor(getModel().isPressed() ? bg.darker() : bg);
                a.fillRoundRect(0, 0, getWidth(), getHeight(), 13, 13);
                if (getModel().isRollover()) {
                    a.setColor(new Color(70, 118, 235, 48));
                    a.fillRoundRect(0, 0, getWidth(), getHeight(), 13, 13);
                }
                if (hasFocus()) {
                    a.setColor(fg);
                    a.drawRoundRect(3, 3, getWidth()-7, getHeight()-7, 9, 9);
                }
                a.dispose();
                super.paintComponent(g);
            }
        };
        b.setUI(new BasicButtonUI());
        b.setContentAreaFilled(false);
        b.setOpaque(false);
        b.setFocusPainted(false);
        b.setRolloverEnabled(true);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setForeground(fg);
        b.setFont(font(14, true));
        b.setBorder(new EmptyBorder(8, 15, 8, 15));
        b.setIconTextGap(8);
        return b;
    }

    static JTextField field(String hint) {
        JTextField f = new JTextField(9) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D a = smooth(g);
                a.setColor(new Color(0xF8FAFD));
                a.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                a.setColor(hasFocus() ? BLUE : new Color(0xCBD6E4));
                a.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 12, 12);
                if (getText().isEmpty() && !hasFocus()) {
                    a.setColor(MUTED);
                    a.setFont(font(13, false));
                    a.drawString(hint, 12, getHeight()/2+5);
                }
                a.dispose();
                super.paintComponent(g);
            }
        };
        f.setOpaque(false);
        f.setBorder(new EmptyBorder(7, 12, 7, 12));
        f.setFont(font(15, true));
        f.setForeground(INK);
        f.getAccessibleContext().setAccessibleName(hint);
        f.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { f.repaint(); }
            @Override public void focusLost(FocusEvent e) { f.repaint(); }
        });
        return f;
    }

    static JScrollPane scrollPane(Component content) {
        JScrollPane pane = new JScrollPane(content);
        pane.setBorder(null);
        pane.getVerticalScrollBar().setUI(new javax.swing.plaf.basic.BasicScrollBarUI() {
            private JButton spacer() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension());
                return b;
            }
            @Override protected JButton createIncreaseButton(int orientation) { return spacer(); }
            @Override protected JButton createDecreaseButton(int orientation) { return spacer(); }
            @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
                g.setColor(WHITE);
                g.fillRect(r.x, r.y, r.width, r.height);
            }
            @Override protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
                Graphics2D a = smooth(g);
                a.setColor(isThumbRollover() ? MUTED : new Color(0xBCCBDF));
                a.fillRoundRect(r.x+4, r.y, r.width-7, r.height, 9, 9);
                a.dispose();
            }
        });
        pane.getVerticalScrollBar().setPreferredSize(new Dimension(14, 0));
        return pane;
    }

    enum Symbol { PARK, CAR, CHECK, CHART, IN, OUT, LAYERS, SETTINGS, ALERT, HISTORY }

    record Glyph(Symbol symbol, Color color, int size) implements Icon {
        public int getIconWidth() { return size; }
        public int getIconHeight() { return size; }

        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D a = smooth(g);
            a.translate(x, y);
            a.scale(size / 24.0, size / 24.0);
            a.setColor(color);
            a.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (symbol) {
                case PARK -> {
                    a.drawRoundRect(3, 3, 18, 18, 5, 5);
                    a.drawLine(10, 17, 10, 7);
                    a.drawRoundRect(10, 7, 6, 6, 4, 4);
                }
                case CAR -> {
                    a.drawPolyline(new int[]{3,6,18,21}, new int[]{11,5,5,11}, 4);
                    a.drawRoundRect(2, 11, 20, 7, 4, 4);
                    for (int i : new int[]{6,18}) {
                        a.drawLine(i,18,i,20);
                        a.fillOval(i-1,13,3,3);
                    }
                }
                case CHECK -> {
                    a.drawOval(2, 2, 20, 20);
                    a.drawPolyline(new int[]{7,11,17}, new int[]{12,16,9}, 3);
                }
                case CHART -> {
                    a.drawArc(3, 3, 18, 18, 90, 270);
                    a.drawLine(12,3,12,12);
                    a.drawLine(12,12,21,12);
                    a.drawArc(4, 0, 20, 20, 0, 90);
                }
                case IN, OUT -> {
                    if (symbol == Symbol.OUT) { a.translate(24,0); a.scale(-1,1); }
                    a.drawPolyline(new int[]{14,21,21,14}, new int[]{3,3,21,21}, 4);
                    a.drawLine(2,12,15,12);
                    a.drawPolyline(new int[]{10,15,10}, new int[]{7,12,17}, 3);
                }
                case LAYERS -> {
                    a.drawPolygon(new int[]{2,12,22,12}, new int[]{8,3,8,13}, 4);
                    for (int i : new int[]{12,16})
                        a.drawPolyline(new int[]{2,12,22}, new int[]{i,i+5,i}, 3);
                }
                case SETTINGS -> {
                    for (int i : new int[]{7,17}) {
                        a.drawLine(2,i,i-3,i);
                        a.drawOval(i-3,i-3,6,6);
                        a.drawLine(i+3,i,22,i);
                    }
                }
                case ALERT -> {
                    a.drawOval(2, 2, 20, 20);
                    a.drawLine(12, 7, 12, 13);
                    a.fillOval(11, 16, 2, 2);
                }
                case HISTORY -> {
                    a.drawOval(2,2,20,20);
                    a.drawLine(12,6,12,12);
                    a.drawLine(12,12,16,15);
                }
            }
            a.dispose();
        }
    }
}
