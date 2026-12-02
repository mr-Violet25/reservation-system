package com.sergis.resort.service;

import com.sergis.resort.model.GalleryItem;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.RoomSiteContent;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The website content editor's business rules. The desktop app writes the same MySQL rows
 * the online portal reads, so a change here is live on the site on the next page load.
 *
 * <p>Photos are copied into the portal's public folder and referenced by a relative path;
 * the database never stores the image bytes.
 */
public final class WebsiteService {

    public static final String SITE_CONTENT_UPDATED = "SITE_CONTENT_UPDATED";
    public static final String ROOM_SITE_UPDATED = "ROOM_SITE_UPDATED";
    public static final String GALLERY_CREATED = "GALLERY_CREATED";
    public static final String GALLERY_UPDATED = "GALLERY_UPDATED";
    public static final String GALLERY_DELETED = "GALLERY_DELETED";
    public static final String SITE_IMAGE_UPLOADED = "SITE_IMAGE_UPLOADED";

    /** Categories the portal's gallery filters understand. */
    public static final List<String> GALLERY_CATEGORIES = List.of(
            "beachfront", "accommodations", "cottages", "dining", "events", "facilities", "activities");

    private static final Set<String> IMAGE_EXTENSIONS =
            Set.of("jpg", "jpeg", "png", "webp", "gif");
    private static final long MAX_IMAGE_BYTES = 8L * 1024 * 1024;
    private static final String UPLOAD_PREFIX = "uploads/";

    /** Editable page fields and the longest value each accepts. */
    private static final Map<String, Integer> CONTENT_LIMITS = new LinkedHashMap<>();

    static {
        CONTENT_LIMITS.put("hero_title", 140);
        CONTENT_LIMITS.put("hero_lead", 400);
        CONTENT_LIMITS.put("about_title", 140);
        CONTENT_LIMITS.put("about_lead", 400);
        CONTENT_LIMITS.put("about_body", 600);
        CONTENT_LIMITS.put("contact_address", 200);
        CONTENT_LIMITS.put("phone_primary", 30);
        CONTENT_LIMITS.put("phone_secondary", 30);
        CONTENT_LIMITS.put("email", 100);
        CONTENT_LIMITS.put("facebook_handle", 60);
        CONTENT_LIMITS.put("facebook_url", 200);
    }

    private final WebsiteRepository repository;
    private final AuditService audit;
    private final Path uploadDirectory;

    public WebsiteService(WebsiteRepository repository, AuditService audit) {
        this.repository = repository;
        this.audit = audit;
        this.uploadDirectory = Paths.get(
                System.getProperty("site.upload.dir", "portal/public/uploads")).toAbsolutePath();
    }

    public Map<String, Integer> contentFields() {
        return Map.copyOf(CONTENT_LIMITS);
    }

    public Map<String, String> content(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.MANAGE_WEBSITE);
        return repository.content();
    }

    public void saveContent(User actor, Map<String, String> values)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_WEBSITE);
        Map<String, String> clean = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String key = entry.getKey();
            Integer limit = CONTENT_LIMITS.get(key);
            if (limit == null) {
                throw new BookingException("Unknown website field: " + key);
            }
            clean.put(key, requireText(entry.getValue(), label(key), limit, true));
        }
        if (clean.isEmpty()) {
            return;
        }
        repository.saveContent(clean);
        audit.record(actor, SITE_CONTENT_UPDATED, "SITE", null,
                "Updated " + clean.size() + " field" + (clean.size() == 1 ? "" : "s"));
    }

    public Map<Integer, RoomSiteContent> roomContent(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.MANAGE_WEBSITE);
        return repository.roomContent();
    }

    public RoomSiteContent roomContent(User actor, int roomId)
            throws AccessDeniedException {
        Authz.require(actor, Permission.MANAGE_WEBSITE);
        return repository.findRoomContent(roomId).orElseGet(() -> RoomSiteContent.empty(roomId));
    }

    public void saveRoomContent(User actor, RoomSiteContent content)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_WEBSITE);
        if (content.roomId() <= 0) {
            throw new BookingException("Choose a room before saving its website listing.");
        }
        int sortOrder = content.sortOrder();
        if (sortOrder < 0 || sortOrder > 999) {
            throw new BookingException("Sort order must be between 0 and 999.");
        }
        RoomSiteContent clean = new RoomSiteContent(
                content.roomId(),
                blankToNull(requireText(content.displayTag(), "Display tag", 40, true)),
                blankToNull(requireText(content.beds(), "Beds", 180, true)),
                blankToNull(requireText(content.highlights(), "Highlights", 500, true)),
                blankToNull(requireText(content.amenities(), "Amenities", 400, true)),
                requireImagePath(content.imagePath()),
                sortOrder);
        repository.saveRoomContent(clean);
        audit.record(actor, ROOM_SITE_UPDATED, "ROOM", clean.roomId(),
                clean.displayTag() == null ? "Website listing updated" : clean.displayTag());
    }

    public List<GalleryItem> gallery(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.MANAGE_WEBSITE);
        return repository.gallery();
    }

    /**
     * Creates a gallery tile when {@code id} is null, otherwise updates it.
     *
     * @return the id of the saved tile
     */
    public int saveGallery(User actor, Integer id, String title, String caption, String category,
                           String imagePath, int sortOrder, boolean active)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_WEBSITE);
        String cleanTitle = requireText(title, "Title", 80, false);
        String cleanCaption = blankToNull(requireText(caption, "Caption", 200, true));
        String cleanCategory = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        if (!GALLERY_CATEGORIES.contains(cleanCategory)) {
            throw new BookingException("Choose a gallery category from the list.");
        }
        if (sortOrder < 0 || sortOrder > 999) {
            throw new BookingException("Sort order must be between 0 and 999.");
        }
        String cleanImage = requireImagePath(imagePath);

        int savedId;
        if (id == null) {
            savedId = repository.insertGallery(cleanTitle, cleanCaption, cleanCategory,
                    cleanImage, sortOrder, active);
            audit.record(actor, GALLERY_CREATED, "GALLERY", savedId, cleanTitle);
        } else {
            repository.updateGallery(id, cleanTitle, cleanCaption, cleanCategory,
                    cleanImage, sortOrder, active);
            savedId = id;
            audit.record(actor, GALLERY_UPDATED, "GALLERY", id, cleanTitle);
        }
        return savedId;
    }

    public void deleteGallery(User actor, int id, String title)
            throws AccessDeniedException {
        Authz.require(actor, Permission.MANAGE_WEBSITE);
        repository.deleteGallery(id);
        audit.record(actor, GALLERY_DELETED, "GALLERY", id, title);
    }

    /**
     * Copies an image into the portal's public uploads folder.
     *
     * @param prefix short, file-safe name such as {@code room-4} or {@code gallery}
     * @return the relative path to store, for example {@code uploads/room-4-1700000000000.jpg}
     */
    public String uploadImage(User actor, File source, String prefix)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_WEBSITE);
        if (source == null || !source.isFile()) {
            throw new BookingException("Choose an image file to upload.");
        }
        String extension = extensionOf(source.getName());
        if (!IMAGE_EXTENSIONS.contains(extension)) {
            throw new BookingException("Use a JPG, PNG, WEBP or GIF image.");
        }
        if (source.length() > MAX_IMAGE_BYTES) {
            throw new BookingException("Images must be 8 MB or smaller.");
        }

        String safePrefix = prefix == null ? "site" : prefix.replaceAll("[^a-zA-Z0-9-]", "");
        if (safePrefix.isBlank()) {
            safePrefix = "site";
        }
        String fileName = safePrefix + "-" + System.currentTimeMillis() + "." + extension;
        try {
            Files.createDirectories(uploadDirectory);
            Files.copy(source.toPath(), uploadDirectory.resolve(fileName),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BookingException(
                    "Could not save the image to " + uploadDirectory + ". Check that the folder is writable.", e);
        }

        String relativePath = UPLOAD_PREFIX + fileName;
        audit.record(actor, SITE_IMAGE_UPLOADED, "SITE", null, relativePath);
        return relativePath;
    }

    /** The folder the desktop app writes photos to; the portal serves it as {@code /uploads}. */
    public Path uploadDirectory() {
        return uploadDirectory;
    }

    /** Resolves a stored relative path to a local file, or null when it is not a safe upload path. */
    public File resolveImage(String relativePath) {
        if (relativePath == null || !relativePath.startsWith(UPLOAD_PREFIX)) {
            return null;
        }
        String name = relativePath.substring(UPLOAD_PREFIX.length());
        if (name.isBlank() || name.contains("..") || name.contains("/") || name.contains("\\")) {
            return null;
        }
        File file = uploadDirectory.resolve(name).toFile();
        return file.isFile() ? file : null;
    }

    private static String requireImagePath(String value) throws BookingException {
        String clean = blankToNull(requireText(value, "Photo path", 255, true));
        if (clean == null) {
            return null;
        }
        if (!clean.startsWith(UPLOAD_PREFIX)
                || clean.substring(UPLOAD_PREFIX.length()).contains("..")
                || clean.substring(UPLOAD_PREFIX.length()).contains("/")
                || clean.substring(UPLOAD_PREFIX.length()).contains("\\")) {
            throw new BookingException("The photo path must point at a file inside uploads/.");
        }
        return clean;
    }

    private static String requireText(String value, String label, int maxLength, boolean optional)
            throws BookingException {
        String clean = value == null ? "" : value.trim();
        if (!optional && clean.isEmpty()) {
            throw new BookingException(label + " is required.");
        }
        if (clean.length() > maxLength) {
            throw new BookingException(label + " must be at most " + maxLength + " characters.");
        }
        return clean;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static String extensionOf(String fileName) {
        int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String label(String key) {
        return switch (key) {
            case "hero_title" -> "Hero title";
            case "hero_lead" -> "Hero introduction";
            case "about_title" -> "About heading";
            case "about_lead" -> "About introduction";
            case "about_body" -> "About paragraph";
            case "contact_address" -> "Address";
            case "phone_primary" -> "Primary phone";
            case "phone_secondary" -> "Secondary phone";
            case "email" -> "Email address";
            case "facebook_handle" -> "Facebook handle";
            case "facebook_url" -> "Facebook link";
            default -> key;
        };
    }
}
