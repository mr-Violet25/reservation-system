package com.sergis.resort.ui;

import com.github.lgooddatepicker.components.DatePicker;
import com.github.lgooddatepicker.components.DatePickerSettings;
import com.sergis.resort.Services;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;
import com.sergis.resort.service.ReservationListItem;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import javax.swing.table.TableCellRenderer;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Path2D;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Two weeks of rooms by day. A stay is drawn as one continuous bar from arrival to the last
 * night, coloured by status; the bar opens the reservation, and an empty cell offers a new
 * booking for that room and date.
 */
public final class CalendarPanel extends JPanel implements Refreshable {

    private static final int DAYS = 14;
    private static final int ROW_HEIGHT = 44;
    private static final int HEADER_HEIGHT = 56;
    private static final int ROW_HEADER_WIDTH = 160;
    private static final int MIN_COLUMN_WIDTH = 66;

    private static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEE");
    private static final Color GRID = new Color(0xE9, 0xDF, 0xCF);

    private final Services services;
    private final User actor;

    private final CalendarTableModel model = new CalendarTableModel();
    private final JTable table = new JTable(model);
    private final JLabel rangeLabel = Ui.pageSubtitle("");
    private final JLabel footerLabel = new JLabel();
    private final JPanel gridHolder = new JPanel(new CardLayout());
    private final JLabel emptyLabel = new JLabel("No active rooms to show.", JLabel.CENTER);
    private final DatePicker jumpPicker;
    private final JScrollPane scroll;
    private final Timer wheelTimer = new Timer(160, e -> applyWheelShift());
    private int wheelNotches;
    private LocalDate start = LocalDate.now();

    public CalendarPanel(Services services, User actor) {
        this.services = services;
        this.actor = actor;
        setLayout(new BorderLayout(0, 16));
        setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        jumpPicker = datePicker();
        jumpPicker.setDate(LocalDate.now());

        add(buildHeader(), BorderLayout.NORTH);

        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setRowHeight(ROW_HEIGHT);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setCellSelectionEnabled(false);
        table.setRowSelectionAllowed(false);
        table.setColumnSelectionAllowed(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.setBackground(Theme.SURFACE);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setPreferredSize(new Dimension(0, HEADER_HEIGHT));
        table.getTableHeader().setDefaultRenderer(new DateHeaderRenderer(model));
        table.setDefaultRenderer(Object.class, new BookingBarRenderer(model));
        wheelTimer.setRepeats(false);
        table.addMouseWheelListener(this::handleWheel);
        table.getTableHeader().addMouseWheelListener(this::handleWheel);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getButton() != MouseEvent.BUTTON1) {
                    return;
                }
                int row = table.rowAtPoint(event.getPoint());
                int column = table.columnAtPoint(event.getPoint());
                if (row >= 0 && column >= 0) {
                    openCell(table.convertRowIndexToModel(row), table.convertColumnIndexToModel(column));
                }
            }
        });
        table.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent event) {
                int row = table.rowAtPoint(event.getPoint());
                int column = table.columnAtPoint(event.getPoint());
                boolean overStay = row >= 0 && column >= 0
                        && model.getReservation(row, column) != null;
                table.setCursor(Cursor.getPredefinedCursor(
                        overStay ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        });

        scroll = Ui.tableScroll(table);
        scroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                sizeColumns();
            }
        });
        scroll.setCorner(JScrollPane.UPPER_LEFT_CORNER, buildCorner());

        emptyLabel.setFont(Theme.font(Font.PLAIN, 13));
        emptyLabel.setForeground(Theme.MUTED);
        JPanel empty = new JPanel(new BorderLayout());
        empty.setOpaque(false);
        empty.add(emptyLabel, BorderLayout.CENTER);

        gridHolder.setOpaque(false);
        gridHolder.add(scroll, "grid");
        gridHolder.add(empty, "empty");

        add(Ui.card(gridHolder), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        load();
    }

    private JPanel buildHeader() {
        JButton previous = navButton("\u2039", "Previous 14 days");
        previous.addActionListener(e -> shift(-DAYS));
        JButton next = navButton("\u203A", "Next 14 days");
        next.addActionListener(e -> shift(DAYS));
        JButton today = new JButton("Today");
        today.addActionListener(e -> goTo(LocalDate.now()));
        JButton refreshButton = new JButton("Refresh");
        refreshButton.addActionListener(e -> refresh());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(previous);
        actions.add(today);
        actions.add(next);
        actions.add(Box.createHorizontalStrut(6));
        actions.add(refreshButton);

        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(Ui.pageTitle("Calendar"));
        text.add(Box.createVerticalStrut(3));
        text.add(rangeLabel);

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(text, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);

        JPanel jump = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        jump.setOpaque(false);
        jump.add(new JLabel("Jump to"));
        jump.add(jumpPicker);
        JButton go = new JButton("Go");
        go.addActionListener(e -> {
            if (jumpPicker.getDate() != null) {
                goTo(jumpPicker.getDate());
            }
        });
        jump.add(go);

        JPanel legend = new JPanel(new FlowLayout(FlowLayout.RIGHT, 16, 0));
        legend.setOpaque(false);
        legend.add(legendChip("Confirmed", Theme.CAL_CONFIRMED_BG, Theme.CAL_CONFIRMED_LINE));
        legend.add(legendChip("Checked in", Theme.CAL_CHECKIN_BG, Theme.CAL_CHECKIN_LINE));
        legend.add(legendChip("Today", Theme.CAL_TODAY_CHIP, Theme.CAL_TODAY_LINE));

        JPanel toolbar = new JPanel(new BorderLayout(12, 0));
        toolbar.setOpaque(false);
        toolbar.add(jump, BorderLayout.WEST);
        toolbar.add(legend, BorderLayout.EAST);

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setOpaque(false);
        top.add(header);
        top.add(Box.createVerticalStrut(14));
        top.add(Ui.card(toolbar));
        return top;
    }

    private static JButton navButton(String text, String tooltip) {
        JButton button = new JButton(text);
        button.setToolTipText(tooltip);
        button.setFont(Theme.font(Font.BOLD, 16));
        button.setMargin(new java.awt.Insets(0, 0, 0, 0));
        button.setPreferredSize(new Dimension(38, 30));
        return button;
    }

    private static JLabel legendChip(String text, Color fill, Color line) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.PLAIN, 11));
        label.setForeground(Theme.MUTED);
        label.setIconTextGap(6);
        label.setIcon(new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(fill);
                g2.fillRoundRect(x, y, 13, 13, 6, 6);
                g2.setColor(line);
                g2.drawRoundRect(x, y, 13, 13, 6, 6);
                g2.dispose();
            }

            @Override
            public int getIconWidth() {
                return 14;
            }

            @Override
            public int getIconHeight() {
                return 14;
            }
        });
        return label;
    }

    private static JPanel buildCorner() {
        JPanel corner = new JPanel(new BorderLayout());
        corner.setBackground(Theme.HEADER_TINT);
        corner.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 1, Theme.BORDER));
        JLabel label = new JLabel("ROOM");
        label.setFont(Theme.font(Font.BOLD, 9));
        label.setForeground(Theme.MUTED);
        label.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 0));
        corner.add(label, BorderLayout.CENTER);
        return corner;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        JLabel hint = new JLabel("Click a free cell to book  \u00B7  click a stay to open it  \u00B7  scroll to move dates");
        hint.setFont(Theme.font(Font.PLAIN, 11));
        hint.setForeground(Theme.FAINT);
        footerLabel.setFont(Theme.font(Font.BOLD, 11));
        footerLabel.setForeground(Theme.MUTED);
        footer.add(hint, BorderLayout.WEST);
        footer.add(footerLabel, BorderLayout.EAST);
        return footer;
    }

    private void shift(int days) {
        goTo(start.plusDays(days));
    }

    /** Moves the window to the week containing {@code date}, cancelling any pending wheel step. */
    private void goTo(LocalDate date) {
        start = date;
        jumpPicker.setDate(start);
        refresh();
    }

    @Override
    public void onShown() {
        refresh();
    }

    private void refresh() {
        cancelPendingWheel();
        load();
    }

    /**
     * Wheel over the calendar moves the 14-day window. If the grid itself has to scroll, the
     * wheel scrolls rooms (or days on a narrow window) instead; hold Shift to always move dates.
     */
    private void handleWheel(MouseWheelEvent event) {
        int direction = Integer.signum(event.getWheelRotation());
        if (direction == 0) {
            return;
        }
        if (event.isShiftDown()) {
            event.consume();
            wheelNotches += direction;
            wheelTimer.restart();
            return;
        }

        JScrollBar vertical = scroll.getVerticalScrollBar();
        if (vertical.isVisible()) {
            int step = Math.max(ROW_HEIGHT, vertical.getUnitIncrement() * 3);
            vertical.setValue(vertical.getValue() + direction * step);
            event.consume();
            return;
        }

        JScrollBar horizontal = scroll.getHorizontalScrollBar();
        if (horizontal.isVisible()) {
            int step = Math.max(MIN_COLUMN_WIDTH, horizontal.getUnitIncrement() * 3);
            horizontal.setValue(horizontal.getValue() + direction * step);
            event.consume();
            return;
        }

        event.consume();
        wheelNotches += direction;
        wheelTimer.restart();
    }

    private void applyWheelShift() {
        if (wheelNotches == 0) {
            return;
        }
        int notches = wheelNotches;
        wheelNotches = 0;
        start = start.plusDays((long) notches * DAYS);
        jumpPicker.setDate(start);
        load();
    }

    private void cancelPendingWheel() {
        wheelTimer.stop();
        wheelNotches = 0;
    }

    private void load() {
        LocalDate from = start;
        LocalDate to = start.plusDays(DAYS);
        Async.runQuietly(() -> {
            List<Room> rooms = services.rooms().list(actor).stream().filter(Room::active).toList();
            List<ReservationListItem> reservations = services.reservations().calendar(actor, from, to);
            return new Data(rooms, reservations);
        }, data -> render(from, data), error -> {
        });
    }

    private void render(LocalDate requestedStart, Data data) {
        start = requestedStart;
        model.setData(data.rooms(), start, DAYS, data.reservations());
        rangeLabel.setText(Ui.date(start) + "  \u2013  " + Ui.date(start.plusDays(DAYS - 1))
                + "  \u00B7  " + (data.rooms().isEmpty() ? "no active rooms"
                : data.rooms().size() + (data.rooms().size() == 1 ? " room" : " rooms")));

        JList<Room> rowHeader = new JList<>(data.rooms().toArray(new Room[0]));
        rowHeader.setFixedCellWidth(ROW_HEADER_WIDTH);
        rowHeader.setFixedCellHeight(ROW_HEIGHT);
        rowHeader.setCellRenderer(new RoomCellRenderer());
        rowHeader.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        rowHeader.setFocusable(false);
        rowHeader.setBackground(Theme.SURFACE);
        rowHeader.addMouseWheelListener(this::handleWheel);
        scroll.setRowHeaderView(rowHeader);

        sizeColumns();

        ((CardLayout) gridHolder.getLayout()).show(gridHolder,
                data.rooms().isEmpty() ? "empty" : "grid");

        int stays = data.reservations().size();
        footerLabel.setText(stays == 0 ? "No stays in this period"
                : stays + (stays == 1 ? " stay" : " stays") + " in this period");
    }

    /** Fills the viewport when there is room, and scrolls horizontally when there is not. */
    private void sizeColumns() {
        int columns = model.getColumnCount();
        if (columns == 0) {
            return;
        }
        // The vertical scrollbar can appear after this sizing pass; reserve its width so the
        // last day column is never clipped in half.
        int available = scroll.getViewport().getWidth()
                - scroll.getVerticalScrollBar().getPreferredSize().width;
        if (available <= 0) {
            return;
        }
        int width = Math.max(MIN_COLUMN_WIDTH, available / columns);
        for (int column = 0; column < columns; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(width);
            table.getColumnModel().getColumn(column).setWidth(width);
        }
    }

    private void openCell(int row, int column) {
        ReservationListItem reservation = model.getReservation(row, column);
        Room room = model.getRoom(row);
        LocalDate date = model.dateAt(column);
        if (reservation != null) {
            ReservationDialog.show(this, services, actor, reservation, this::load);
            return;
        }
        if (!Ui.confirm(this, "Create a reservation for " + room.name() + " arriving " + Ui.date(date) + "?",
                "New reservation")) {
            return;
        }
        ReservationDialog.showNew(this, services, actor, room, date, this::load);
    }

    private static DatePicker datePicker() {
        DatePickerSettings settings = new DatePickerSettings();
        settings.setFormatForDatesCommonEra("MMM d, yyyy");
        settings.setFormatForDatesBeforeCommonEra("MMM d, yyyy");
        DatePicker picker = new DatePicker(settings);
        picker.setPreferredSize(new Dimension(150, 26));
        return picker;
    }

    private static Path2D bar(double x, double y, double width, double height,
                              double leftArc, double rightArc) {
        double left = Math.min(leftArc, Math.min(width, height) / 2);
        double right = Math.min(rightArc, Math.min(width, height) / 2);
        Path2D.Double path = new Path2D.Double();
        path.moveTo(x + left, y);
        path.lineTo(x + width - right, y);
        if (right > 0) {
            path.quadTo(x + width, y, x + width, y + right);
        }
        path.lineTo(x + width, y + height - right);
        if (right > 0) {
            path.quadTo(x + width, y + height, x + width - right, y + height);
        }
        path.lineTo(x + left, y + height);
        if (left > 0) {
            path.quadTo(x, y + height, x, y + height - left);
        }
        path.lineTo(x, y + left);
        if (left > 0) {
            path.quadTo(x, y, x + left, y);
        }
        path.closePath();
        return path;
    }

    private record Data(List<Room> rooms, List<ReservationListItem> reservations) {
    }

    /** Weekday and day number, with today marked by a filled accent circle. */
    private static final class DateHeaderRenderer extends JComponent implements TableCellRenderer {

        private final CalendarTableModel model;
        private LocalDate date;
        private boolean today;
        private boolean weekend;

        private DateHeaderRenderer(CalendarTableModel model) {
            this.model = model;
            setOpaque(true);
        }

        @Override
        public Component getTableCellRendererComponent(JTable source, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            date = model.dateAt(column);
            today = date.equals(LocalDate.now());
            weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY
                    || date.getDayOfWeek() == DayOfWeek.SUNDAY;
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            int width = getWidth();
            int height = getHeight();

            g2.setColor(today ? Theme.ACCENT_SOFT
                    : (weekend ? Theme.CAL_WEEKEND_HEADER : Theme.HEADER_TINT));
            g2.fillRect(0, 0, width, height);
            g2.setColor(Theme.BORDER);
            g2.fillRect(width - 1, 0, 1, height);
            g2.fillRect(0, height - 1, width, 1);

            g2.setFont(Theme.font(Font.BOLD, 9));
            g2.setColor(today ? Theme.CAL_TODAY_LINE : (weekend ? Theme.AMBER : Theme.MUTED));
            String weekday = WEEKDAY.format(date).toUpperCase(Locale.ROOT);
            FontMetrics weekdayMetrics = g2.getFontMetrics();
            g2.drawString(weekday, (width - weekdayMetrics.stringWidth(weekday)) / 2, 16);

            g2.setFont(Theme.font(Font.BOLD, 15));
            String day = Integer.toString(date.getDayOfMonth());
            FontMetrics dayMetrics = g2.getFontMetrics();
            int circle = 28;
            int circleTop = 21;
            int baseline = circleTop + (circle - dayMetrics.getHeight()) / 2 + dayMetrics.getAscent();
            int centerX = width / 2;
            if (today) {
                g2.setColor(Theme.CAL_TODAY_LINE);
                g2.fillOval(centerX - circle / 2, circleTop, circle, circle);
            }
            g2.setColor(today ? Color.WHITE : Theme.TEXT);
            g2.drawString(day, centerX - dayMetrics.stringWidth(day) / 2, baseline);
            g2.dispose();
        }
    }

    /** Paints the day cell and, when occupied, a rounded stay bar that spans adjacent days. */
    private static final class BookingBarRenderer extends JComponent implements TableCellRenderer {

        private final CalendarTableModel model;
        private int modelRow;
        private int modelColumn;
        private LocalDate date;
        private ReservationListItem reservation;
        private boolean start;
        private boolean end;
        private boolean today;
        private boolean weekend;

        private BookingBarRenderer(CalendarTableModel model) {
            this.model = model;
            setOpaque(true);
        }

        @Override
        public Component getTableCellRendererComponent(JTable source, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            modelRow = source.convertRowIndexToModel(row);
            modelColumn = source.convertColumnIndexToModel(column);
            date = model.dateAt(modelColumn);
            reservation = model.getReservation(modelRow, modelColumn);
            start = model.isStart(modelRow, modelColumn);
            end = model.isEnd(modelRow, modelColumn);
            today = date.equals(LocalDate.now());
            weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY
                    || date.getDayOfWeek() == DayOfWeek.SUNDAY;
            if (reservation == null) {
                setToolTipText("Click to book " + model.getRoom(modelRow).name()
                        + " arriving " + Ui.date(date));
            } else {
                setToolTipText(reservation.guestName() + "  \u00B7  " + reservation.status()
                        + "  \u00B7  " + Ui.date(reservation.checkIn()) + " \u2013 "
                        + Ui.date(reservation.checkOut()) + "  \u00B7  "
                        + Ui.money(reservation.total()));
            }
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            int width = getWidth();
            int height = getHeight();

            // Layer 1: the column background. Today is only a tint behind everything else.
            g2.setColor(today ? Theme.CAL_TODAY_BG : (weekend ? Theme.WEEKEND : Theme.SURFACE));
            g2.fillRect(0, 0, width, height);

            // Layer 2: the stay bar. Its status colours are opaque, so the tint cannot show
            // through and the bar always reads above the Today column background.
            if (reservation != null) {
                boolean confirmed = reservation.status() == ReservationStatus.CONFIRMED
                        || reservation.status() == ReservationStatus.PENDING;
                Color fill = confirmed ? Theme.CAL_CONFIRMED_BG : Theme.CAL_CHECKIN_BG;
                Color line = confirmed ? Theme.CAL_CONFIRMED_LINE : Theme.CAL_CHECKIN_LINE;
                Color text = confirmed ? Theme.CAL_CONFIRMED_TEXT : Theme.CAL_CHECKIN_TEXT;

                int top = 7;
                int barHeight = height - top * 2;
                double arc = Math.min(16, barHeight);
                double left = start ? 4 : 0;
                double right = end ? 4 : 0;
                double barWidth = Math.max(1, width - left - right);
                Path2D bar = bar(left, top, barWidth, barHeight,
                        start ? arc : 0, end ? arc : 0);

                g2.setColor(fill);
                g2.fill(bar);
                g2.setColor(line);
                g2.setStroke(new BasicStroke(1f));
                g2.draw(bar);

                // Draw the name once across the whole bar: each cell paints the same string at
                // an offset, so the slices line up and read as one continuous label.
                LocalDate firstVisible = reservation.checkIn().isBefore(model.start())
                        ? model.start() : reservation.checkIn();
                int startColumn = (int) java.time.temporal.ChronoUnit.DAYS.between(
                        model.start(), firstVisible);
                if (modelColumn >= startColumn) {
                    boolean clippedLeft = reservation.checkIn().isBefore(model.start());
                    double textInset = clippedLeft ? 8 : 12;
                    g2.setFont(Theme.font(Font.BOLD, 11));
                    g2.setColor(text);
                    FontMetrics metrics = g2.getFontMetrics();
                    Shape clip = g2.getClip();
                    g2.clip(bar);
                    double textX = textInset - (modelColumn - startColumn) * (double) width;
                    int textY = top + (barHeight - metrics.getHeight()) / 2 + metrics.getAscent();
                    String prefix = clippedLeft ? "\u2039 " : "";
                    g2.drawString(prefix + reservation.guestName(), (float) textX, textY);
                    g2.setClip(clip);
                }
            }

            // Layer 3: grid lines last, so the day columns stay separated over the stay bars.
            g2.setColor(GRID);
            g2.fillRect(width - 1, 0, 1, height);
            g2.fillRect(0, height - 1, width, 1);
            g2.dispose();
        }
    }

    /** Room name, capacity and type down the side, so the grid reads without the Rooms tab. */
    private static final class RoomCellRenderer extends JPanel implements ListCellRenderer<Room> {

        private final JLabel name = new JLabel();
        private final JLabel pax = new JLabel();
        private final JLabel type = new JLabel();

        private RoomCellRenderer() {
            setLayout(new BorderLayout(0, 2));
            setOpaque(true);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 1, Theme.BORDER),
                    BorderFactory.createEmptyBorder(6, 14, 6, 10)));

            name.setFont(Theme.font(Font.BOLD, 12));
            name.setForeground(Theme.TEXT);

            pax.setFont(Theme.font(Font.BOLD, 9));
            pax.setForeground(Theme.ACCENT_DARK);
            pax.setOpaque(true);
            pax.setBackground(Theme.ACCENT_SOFT);
            pax.setBorder(BorderFactory.createEmptyBorder(1, 6, 1, 6));
            pax.putClientProperty("JComponent.roundRect", true);

            JPanel top = new JPanel(new BorderLayout(6, 0));
            top.setOpaque(false);
            top.add(name, BorderLayout.CENTER);
            top.add(pax, BorderLayout.EAST);

            type.setFont(Theme.font(Font.PLAIN, 9));
            type.setForeground(Theme.MUTED);

            add(top, BorderLayout.NORTH);
            add(type, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Room> list, Room room, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            name.setText(room.name());
            pax.setText(room.capacity() + (room.capacity() == 1 ? " guest" : " guests"));
            type.setText(room.type());
            setBackground(Theme.SURFACE);
            return this;
        }
    }
}
