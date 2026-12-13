package com.sergis.resort.service;

import com.sergis.resort.model.GalleryItem;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.RoomSiteContent;
import com.sergis.resort.model.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebsiteServiceTest {

    @TempDir
    Path uploads;

    private InMemoryWebsiteRepository repository;
    private InMemoryAuditRepository audit;
    private WebsiteService service;
    private User admin;
    private User frontDesk;

    @BeforeEach
    void setUp() {
        System.setProperty("site.upload.dir", uploads.toString());
        repository = new InMemoryWebsiteRepository();
        audit = new InMemoryAuditRepository();
        service = new WebsiteService(repository, new AuditService(audit));
        admin = new User(1, "admin", "Admin", Role.MANAGER, true, LocalDateTime.now(), null);
        frontDesk = new User(2, "desk", "Desk", Role.FRONT_DESK, true, LocalDateTime.now(), null);
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("site.upload.dir");
    }

    @Test
    void frontDeskCannotEditTheWebsite() {
        assertThrows(AccessDeniedException.class, () -> service.content(frontDesk));
        assertThrows(AccessDeniedException.class,
                () -> service.saveContent(frontDesk, Map.of("hero_title", "Hello")));
    }

    @Test
    void savesKnownContentFieldsAndAudits() throws Exception {
        service.saveContent(admin, Map.of(
                "hero_title", "A quiet stretch of *Leyte coastline*, all yours.",
                "email", "hello@example.com"));

        assertEquals("hello@example.com", repository.content().get("email"));
        assertTrue(audit.hasAction(WebsiteService.SITE_CONTENT_UPDATED));
    }

    @Test
    void rejectsUnknownFieldsAndOverlongValues() {
        assertThrows(BookingException.class,
                () -> service.saveContent(admin, Map.of("not_a_field", "x")));
        assertThrows(BookingException.class,
                () -> service.saveContent(admin, Map.of("phone_primary", "1".repeat(31))));
    }

    @Test
    void roomContentBlanksBecomeNull() throws Exception {
        service.saveRoomContent(admin, new RoomSiteContent(
                4, "Family", "  ", "", "Spacious", null, 20));

        RoomSiteContent saved = repository.findRoomContent(4).orElseThrow();
        assertEquals("Family", saved.displayTag());
        assertNull(saved.beds());
        assertNull(saved.highlights());
        assertEquals(20, saved.sortOrder());
        assertTrue(audit.hasAction(WebsiteService.ROOM_SITE_UPDATED));
    }

    @Test
    void roomContentRejectsPathsOutsideUploads() {
        assertThrows(BookingException.class, () -> service.saveRoomContent(admin,
                new RoomSiteContent(1, "Standard", null, null, null, "images/room.jpg", 0)));
        assertThrows(BookingException.class, () -> service.saveRoomContent(admin,
                new RoomSiteContent(1, "Standard", null, null, null, "uploads/../secret.jpg", 0)));
    }

    @Test
    void galleryValidationAndCrudAreAudited() throws Exception {
        assertThrows(BookingException.class, () -> service.saveGallery(admin, null, "Pool",
                null, "poolside", null, 10, true));

        int id = service.saveGallery(admin, null, "Shoreline", "Low tide", "beachfront",
                null, 10, true);
        GalleryItem created = repository.gallery().get(0);
        assertEquals(id, created.id());
        assertTrue(audit.hasAction(WebsiteService.GALLERY_CREATED));

        service.saveGallery(admin, id, "Shoreline", "High tide", "beachfront", null, 20, false);
        assertFalse(repository.gallery().get(0).active());
        assertTrue(audit.hasAction(WebsiteService.GALLERY_UPDATED));

        service.deleteGallery(admin, id, "Shoreline");
        assertTrue(repository.gallery().isEmpty());
        assertTrue(audit.hasAction(WebsiteService.GALLERY_DELETED));
    }

    @Test
    void uploadCopiesTheImageIntoThePortalFolder() throws Exception {
        Path source = uploads.resolve("source.jpg");
        Files.write(source, new byte[] {1, 2, 3, 4});

        String path = service.uploadImage(admin, source.toFile(), "gallery");

        assertTrue(path.startsWith("uploads/"));
        assertNotNull(service.resolveImage(path));
        assertTrue(Files.exists(service.uploadDirectory().resolve(path.substring("uploads/".length()))));
        assertTrue(audit.hasAction(WebsiteService.SITE_IMAGE_UPLOADED));
    }

    @Test
    void uploadRejectsNonImagesAndUnsafePaths() throws Exception {
        Path text = uploads.resolve("notes.txt");
        Files.write(text, new byte[] {1});

        assertThrows(BookingException.class,
                () -> service.uploadImage(admin, text.toFile(), "gallery"));
        assertThrows(AccessDeniedException.class,
                () -> service.uploadImage(frontDesk, text.toFile(), "gallery"));
        assertNull(service.resolveImage("images/898797672.jpg"));
        assertNull(service.resolveImage("uploads/../secret.jpg"));
    }
}
