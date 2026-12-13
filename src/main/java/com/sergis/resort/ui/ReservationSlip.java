package com.sergis.resort.ui;

import com.sergis.resort.service.ReservationListItem;

import javax.swing.JTextArea;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.print.PageFormat;
import java.awt.print.Printable;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A printable booking confirmation for the front desk, on A4 or a receipt printer.
 *
 * <p>The slip repeats the guest-facing booking reference so a guest who booked over the
 * counter gets the same code they can type into the website to view or cancel.
 */
public final class ReservationSlip {

    private ReservationSlip() {
    }

    public static void print(Component parent, ReservationListItem item) {
        if (item == null) {
            return;
        }
        JTextArea text = new JTextArea(buildText(item));
        text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        text.setEditable(false);

        PrinterJob job = PrinterJob.getPrinterJob();
        job.setJobName("Booking " + reference(item));
        job.setPrintable(new Printable() {
            @Override
            public int print(Graphics graphics, PageFormat pageFormat, int pageIndex) {
                if (pageIndex > 0) {
                    return NO_SUCH_PAGE;
                }
                Graphics2D g = (Graphics2D) graphics;
                g.translate(pageFormat.getImageableX(), pageFormat.getImageableY());
                double width = pageFormat.getImageableWidth();
                double scale = Math.min(1.0, width / Math.max(1.0, text.getPreferredSize().width + 8));
                g.scale(scale, scale);
                text.setSize((int) (width / scale), (int) (pageFormat.getImageableHeight() / scale));
                text.printAll(g);
                return PAGE_EXISTS;
            }
        });

        if (!job.printDialog()) {
            return;
        }
        try {
            job.print();
        } catch (PrinterException e) {
            Ui.showError(parent, e);
        }
    }

    static String buildText(ReservationListItem item) {
        BigDecimal serviceCharge = value(item.serviceCharge());
        BigDecimal tax = value(item.taxAmount());
        BigDecimal roomTotal = item.roomTotal();
        BigDecimal discount = value(item.subtotal()).subtract(roomTotal);
        String rule = "-".repeat(52);

        StringBuilder slip = new StringBuilder();
        slip.append("SERGI'S BEACH RESORT AND HOTEL\n");
        slip.append("Sitio Buaya, Barangay Sabang, Palompon, Leyte\n");
        slip.append("+63 905 618 3919  ·  sergisresortandhotel@gmail.com\n\n");
        slip.append("BOOKING CONFIRMATION\n");
        slip.append(rule).append('\n');
        slip.append("Reference    : ").append(reference(item)).append('\n');
        slip.append("Reservation  : #").append(item.id()).append('\n');
        slip.append("Booked       : ").append(Ui.dateTime(item.createdAt())).append('\n');
        slip.append(rule).append('\n');
        slip.append("Guest        : ").append(item.guestName()).append('\n');
        slip.append("Room         : ").append(item.roomName()).append('\n');
        slip.append("Check-in     : ").append(Ui.date(item.checkIn()))
                .append("  ").append(Ui.time(item.checkInTime())).append('\n');
        slip.append("Check-out    : ").append(Ui.date(item.checkOut()))
                .append("  ").append(Ui.time(item.checkOutTime())).append('\n');
        slip.append("Nights       : ").append(item.nights()).append('\n');
        slip.append("Guests       : ").append(item.numGuests()).append('\n');
        slip.append("Status       : ").append(item.status().name().replace('_', ' ')).append('\n');
        slip.append(rule).append('\n');

        slip.append(line("Room total", Ui.money(roomTotal)));
        if (discount.signum() > 0) {
            slip.append(line("Discount", "-" + Ui.money(discount)));
        }
        if (serviceCharge.signum() > 0) {
            slip.append(line("Service charge", Ui.money(serviceCharge)));
        }
        if (tax.signum() > 0) {
            slip.append(line("Tax", Ui.money(tax)));
        }
        slip.append(line("TOTAL", Ui.money(item.total())));
        slip.append(line("Paid", Ui.money(item.paid())));
        slip.append(line("BALANCE", Ui.money(item.balance())));
        slip.append(rule).append('\n');
        slip.append("Keep this reference. View or cancel online at\n");
        slip.append("the resort website under \"My booking\".\n\n");
        slip.append("Thank you for staying with us.\n");
        return slip.toString();
    }

    private static String reference(ReservationListItem item) {
        return item.bookingReference() == null || item.bookingReference().isBlank()
                ? "RES-" + item.id()
                : item.bookingReference();
    }

    private static BigDecimal value(BigDecimal amount) {
        return (amount == null ? BigDecimal.ZERO : amount).setScale(2, RoundingMode.HALF_UP);
    }

    /** Left label, right-aligned amount, on a fixed-width line that a receipt can print. */
    private static String line(String label, String amount) {
        int width = 52;
        int spaces = Math.max(1, width - label.length() - amount.length());
        return label + " ".repeat(spaces) + amount + '\n';
    }
}
