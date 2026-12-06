package com.sergis.resort.ui;

import java.nio.file.Path;

/**
 * Product identity and the legal documents the console shows. Keeping them in one place means
 * the splash screen, the setup wizard, the Help menu and the About window all quote the same
 * name and the same terms version.
 */
public final class AppInfo {

    public static final String PRODUCT = "Sergi's Beach Resort";
    public static final String EDITION = "Reservation & Front Desk Console";
    public static final String VERSION = "1.0.0";
    public static final String RELEASE = "December 2026";

    /** Bump when the terms change, so every account is asked for acceptance again. */
    public static final String TERMS_VERSION = "1.0";

    public static final String PUBLISHER = "Sergi's Beach Resort and Hotel";
    public static final String ADDRESS =
            "Sitio Buaya, Barangay Sabang, Palompon, Leyte 6538, Philippines";
    public static final String SUPPORT_EMAIL = "sergisresortandhotel@gmail.com";
    public static final String SUPPORT_PHONE = "+63 905 618 3919";

    private AppInfo() {
    }

    /** The rotating application log, as an absolute path, for support and diagnostics. */
    public static Path logFolder() {
        return Path.of("logs").toAbsolutePath().normalize();
    }

    /**
     * A short, human-readable database description. MariaDB reports its version behind a
     * "5.5.5-" compatibility prefix, which would otherwise read as a decade-old MySQL.
     */
    public static String databaseLabel(String product, String version) {
        String reported = version == null ? "" : version.trim();
        String name = product == null || product.isBlank() ? "Database" : product;
        if (reported.contains("MariaDB")) {
            name = "MariaDB";
            reported = reported.replaceFirst("^5\\.5\\.5-", "");
            int dash = reported.indexOf('-');
            if (dash > 0) {
                reported = reported.substring(0, dash);
            }
        } else {
            int space = reported.indexOf(' ');
            if (space > 0) {
                reported = reported.substring(0, space);
            }
        }
        return reported.isBlank() ? name : name + " " + reported;
    }

    public static final String TERMS_TEXT = """
            TERMS OF USE
            Version 1.0  ·  Effective 7 December 2026
            Sergi's Beach Resort and Hotel, Sitio Buaya, Barangay Sabang, Palompon, Leyte

            1. ACCEPTANCE
            This console is licensed, not sold. By installing, opening or using it, the resort
            and every staff member who signs in agree to these Terms of Use. If you do not
            accept them, do not use the console and return the account to a manager.

            2. LICENCE
            Sergi's Beach Resort and Hotel grants its staff a non-exclusive, non-transferable,
            revocable licence to use this console on resort equipment for resort operations:
            reservations, guest records, payments, housekeeping, reporting and the public
            website content that the console manages. The console may not be resold,
            sublicensed, rented or distributed outside the resort.

            3. ACCOUNTS AND SECURITY
            - One account belongs to one person. Sharing credentials or signing in for a
              colleague is not permitted.
            - Passwords must be at least eight characters and must not be reused from another
              service. Use "Change password" rather than writing it down.
            - The console locks itself after the configured idle period. Lock it when you
              leave the desk.
            - Every action is written to the audit trail with the account that performed it.
              Accounts of staff who leave must be deactivated, never reused.
            - Do not attempt to bypass a permission, alter the audit trail, or access data you
              do not need for your role.

            4. PERMITTED USE
            The console may be used only for the resort's own reservation and front-desk work.
            Reverse engineering, decompiling, modifying the software for redistribution, or
            copying guest data for any other purpose is prohibited. Reports and exports are for
            resort management and lawful reporting only.

            5. ACCURATE RECORDS
            Staff must record accurate guest details, rates, payments and housekeeping states.
            Rates, discounts and refunds follow the permissions and limits set by management.
            Records may not be deleted outside the application, because the audit trail and
            financial reports depend on them.

            6. GUEST DATA
            Guest personal data handled by this console is processed under the Privacy Notice
            below and the Philippine Data Privacy Act of 2012 (RA 10173). Staff may view guest
            data only as needed to serve the guest.

            7. BACKUPS AND AVAILABILITY
            The console is provided "as is". The resort is responsible for keeping the MySQL
            database running and for taking regular dumps that are stored off this machine. No
            software can guarantee against power loss, failed disks or operator error, and the
            resort accepts no liability for data that was not backed up.

            8. LIMITATION OF LIABILITY
            To the fullest extent permitted by Philippine law, the publisher is not liable for
            indirect, incidental or consequential loss, lost profits, or loss of data arising
            from use of the console. Nothing in these terms limits liability that cannot be
            limited by law.

            9. SUPPORT, UPDATES AND CHANGES
            Support is provided by the resort's management during front-desk hours. Updates may
            be installed by management; this window shows the version and terms version in
            Help > About. If the terms change, the new version is presented for acceptance
            before the console is used again.

            10. TERMINATION
            Management may suspend or close any account at any time. This licence ends when a
            staff member's employment or engagement with the resort ends, or if these terms are
            breached. Data retention after termination follows the Privacy Notice.

            11. GOVERNING LAW
            These terms are governed by the laws of the Republic of the Philippines. Disputes
            are subject to the courts of Palompon, Leyte.

            Questions about these terms: sergisresortandhotel@gmail.com · +63 905 618 3919
            """;

    public static final String PRIVACY_TEXT = """
            PRIVACY NOTICE
            Version 1.0  ·  Effective 7 December 2026
            Sergi's Beach Resort and Hotel (the personal information controller),
            Sitio Buaya, Barangay Sabang, Palompon, Leyte 6538, Philippines

            1. WHAT THIS NOTICE COVERS
            This notice explains how the reservation console and the resort's booking website
            collect, use, store and protect personal information, in line with the Philippine
            Data Privacy Act of 2012 (RA 10173) and its implementing rules.

            2. INFORMATION WE COLLECT
            Guest records: full name, mobile number, email address, address, stay history,
            requests, and any government ID details a guest chooses to show at check-in.
            Booking records: room, dates, rates, deposits, payments, references and messages
            exchanged with the front desk. Staff records: full name, username, role, password
            hash, sign-in times and actions written to the audit trail. Technical records:
            application logs and database backups kept on resort equipment.

            Passwords are stored only as bcrypt hashes. The console never stores a readable
            password and cannot show one to anyone.

            3. WHY WE PROCESS IT
            To take, confirm, change and honour reservations; to check guests in and out; to
            record deposits, payments and refunds; to answer guest messages; to keep accounting
            and other records the resort is required by law to keep; to protect the resort and
            its guests through the audit trail; and to operate the website's own booking pages.

            4. LAWFUL BASIS
            Processing is generally necessary to perform the reservation contract, to comply
            with legal obligations (including accounting and tax rules), and for the resort's
            legitimate interests in security and record-keeping. Where consent is required, it
            is requested separately and can be withdrawn.

            5. WHO CAN SEE IT
            Access is limited by role. Front Desk sees the guest and booking details needed to
            serve the guest; Managers and Admins see reports and the audit trail. No guest data
            is sold, rented or shared with advertisers. Information is disclosed to third
            parties only when required by law, or with the guest's consent.

            6. WHERE IT LIVES
            The database runs on MySQL on resort premises and is reachable only from the local
            network. Backups are stored off the machine by resort management. Online bookings
            and messages travel between the resort's own website and this database; the resort
            does not use a cloud reservation service for this console.

            7. HOW LONG WE KEEP IT
            Booking, payment and accounting records are kept for the period required by
            Philippine accounting and tax rules, then disposed of securely. Guest messages are
            kept while they are needed to serve the stay. Staff accounts are deactivated when a
            person leaves and removed once the retention period ends. Audit entries are kept
            for accountability and are not deleted on request.

            8. HOW WE PROTECT IT
            Role-based permissions, hashed passwords, a database account limited to the rights
            the application uses, an automatic lock-out after the configured idle period, an
            audit trail of changes, and periodic backups with retention limits.

            9. YOUR RIGHTS
            A data subject may be informed, object to processing, request access, ask for
            correction, request erasure or blocking, claim damages, and file a complaint with
            the National Privacy Commission (privacy.gov.ph). Requests can be made at the front
            desk or by email to sergisresortandhotel@gmail.com. The resort answers within the
            period set by the implementing rules.

            10. MINORS
            Bookings are made by adults. A minor's details are recorded only as part of a
            family or group stay and are handled with the same safeguards.

            11. CHANGES TO THIS NOTICE
            This notice may be updated when the law or resort practice changes. The current
            version number is shown in this window; a new version is presented for acceptance
            before the console is used again.

            Data protection contact: sergisresortandhotel@gmail.com · +63 905 618 3919
            """;
}
