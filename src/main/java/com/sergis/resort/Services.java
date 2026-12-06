package com.sergis.resort;

import com.sergis.resort.repo.Database;
import com.sergis.resort.repo.JdbcAuditRepository;
import com.sergis.resort.repo.JdbcChatRepository;
import com.sergis.resort.repo.JdbcDepositClaimRepository;
import com.sergis.resort.repo.JdbcGuestRepository;
import com.sergis.resort.repo.JdbcHousekeepingRepository;
import com.sergis.resort.repo.JdbcPaymentRepository;
import com.sergis.resort.repo.JdbcRateRuleRepository;
import com.sergis.resort.repo.JdbcReservationRepository;
import com.sergis.resort.repo.JdbcRoomBlockRepository;
import com.sergis.resort.repo.JdbcRoomRepository;
import com.sergis.resort.repo.JdbcSettingsRepository;
import com.sergis.resort.repo.JdbcStaffChatRepository;
import com.sergis.resort.repo.JdbcTermsRepository;
import com.sergis.resort.repo.JdbcTransactionRunner;
import com.sergis.resort.repo.JdbcUserRepository;
import com.sergis.resort.repo.JdbcWebsiteRepository;
import com.sergis.resort.security.PasswordHasher;
import com.sergis.resort.service.AuditService;
import com.sergis.resort.service.AuthService;
import com.sergis.resort.service.ChatRepository;
import com.sergis.resort.service.ChatService;
import com.sergis.resort.service.DepositClaimRepository;
import com.sergis.resort.service.DepositClaimService;
import com.sergis.resort.service.GuestRepository;
import com.sergis.resort.service.GuestService;
import com.sergis.resort.service.HousekeepingRepository;
import com.sergis.resort.service.HousekeepingService;
import com.sergis.resort.service.PaymentRepository;
import com.sergis.resort.service.PaymentService;
import com.sergis.resort.service.RateRuleRepository;
import com.sergis.resort.service.ReportService;
import com.sergis.resort.service.ReservationRepository;
import com.sergis.resort.service.ReservationService;
import com.sergis.resort.service.RoomBlockRepository;
import com.sergis.resort.service.RoomBlockService;
import com.sergis.resort.service.RoomRepository;
import com.sergis.resort.service.RoomService;
import com.sergis.resort.service.SettingsRepository;
import com.sergis.resort.service.SettingsService;
import com.sergis.resort.service.StaffChatRepository;
import com.sergis.resort.service.StaffChatService;
import com.sergis.resort.service.TermsService;
import com.sergis.resort.service.TransactionRunner;
import com.sergis.resort.service.UserRepository;
import com.sergis.resort.service.UserService;
import com.sergis.resort.service.WebsiteRepository;
import com.sergis.resort.service.WebsiteService;

import java.time.Clock;

/** Builds every repository and service once, and hands them to the screens. */
public record Services(
        Database database,
        AuthService auth,
        UserService users,
        GuestService guests,
        RoomService rooms,
        ReservationService reservations,
        PaymentService payments,
        ReportService reports,
        AuditService audit,
        ChatRepository chatRepository,
        ChatService chat,
        StaffChatRepository staffChatRepository,
        StaffChatService staffChat,
        WebsiteService website,
        RoomBlockService roomBlocks,
        HousekeepingService housekeeping,
        DepositClaimService depositClaims,
        SettingsService systemSettings,
        TermsService terms,
        SettingsRepository settings) {

    public static Services wire(Database database, Clock clock) {
        UserRepository userRepository = new JdbcUserRepository(database);
        GuestRepository guestRepository = new JdbcGuestRepository(database);
        RoomRepository roomRepository = new JdbcRoomRepository(database);
        ReservationRepository reservationRepository = new JdbcReservationRepository(database);
        PaymentRepository paymentRepository = new JdbcPaymentRepository(database);
        SettingsRepository settingsRepository = new JdbcSettingsRepository(database);
        RoomBlockRepository roomBlockRepository = new JdbcRoomBlockRepository(database);
        RateRuleRepository rateRuleRepository = new JdbcRateRuleRepository(database);
        HousekeepingRepository housekeepingRepository = new JdbcHousekeepingRepository(database);
        DepositClaimRepository depositClaimRepository = new JdbcDepositClaimRepository(database);
        TransactionRunner transactions = new JdbcTransactionRunner(database);

        AuditService audit = new AuditService(new JdbcAuditRepository(database));
        PasswordHasher hasher = new PasswordHasher();
        ChatRepository chatRepository = new JdbcChatRepository(database);
        ChatService chat = new ChatService(chatRepository);
        StaffChatRepository staffChatRepository = new JdbcStaffChatRepository(database);
        StaffChatService staffChat = new StaffChatService(staffChatRepository);
        WebsiteRepository websiteRepository = new JdbcWebsiteRepository(database);

        return new Services(
                database,
                new AuthService(userRepository, audit, hasher, clock),
                new UserService(userRepository, audit, hasher),
                new GuestService(guestRepository, audit),
                new RoomService(roomRepository, reservationRepository, rateRuleRepository,
                        audit, clock),
                new ReservationService(roomRepository, guestRepository, reservationRepository,
                        paymentRepository, settingsRepository, roomBlockRepository,
                        rateRuleRepository, audit, transactions, clock, housekeepingRepository),
                new PaymentService(reservationRepository, paymentRepository, audit, transactions),
                new ReportService(roomRepository, reservationRepository),
                audit,
                chatRepository,
                chat,
                staffChatRepository,
                staffChat,
                new WebsiteService(websiteRepository, audit),
                new RoomBlockService(roomBlockRepository, roomRepository, reservationRepository,
                        audit, clock),
                new HousekeepingService(housekeepingRepository, roomRepository, audit),
                new DepositClaimService(depositClaimRepository, reservationRepository,
                        paymentRepository, audit, transactions),
                new SettingsService(settingsRepository, audit),
                new TermsService(new JdbcTermsRepository(database), audit, clock),
                settingsRepository);
    }
}
