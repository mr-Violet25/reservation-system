package com.sergis.resort.repo;

import com.sergis.resort.model.GalleryItem;
import com.sergis.resort.model.RoomSiteContent;
import com.sergis.resort.service.WebsiteRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** JDBC implementation of {@link WebsiteRepository}. */
public final class JdbcWebsiteRepository implements WebsiteRepository {

    private static final String ROOM_COLUMNS =
            "room_id, display_tag, beds, highlights, amenities, image_path, sort_order";
    private static final String GALLERY_COLUMNS =
            "id, title, caption, category, image_path, sort_order, active";

    private final Database database;

    public JdbcWebsiteRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public Map<String, String> content() {
        return database.withConnection(connection -> {
            Map<String, String> result = new LinkedHashMap<>();
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT content_key, content_value FROM site_content ORDER BY content_key");
                 ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("content_key"), rs.getString("content_value"));
                }
            }
            return result;
        });
    }

    @Override
    public void saveContent(Map<String, String> values) {
        if (values == null || values.isEmpty()) {
            return;
        }
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO site_content (content_key, content_value) VALUES (?, ?) "
                            + "ON DUPLICATE KEY UPDATE content_value = VALUES(content_value)")) {
                for (Map.Entry<String, String> entry : values.entrySet()) {
                    statement.setString(1, entry.getKey());
                    statement.setString(2, entry.getValue());
                    statement.addBatch();
                }
                statement.executeBatch();
            }
            return null;
        });
    }

    @Override
    public Map<Integer, RoomSiteContent> roomContent() {
        return database.withConnection(connection -> {
            Map<Integer, RoomSiteContent> result = new LinkedHashMap<>();
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT " + ROOM_COLUMNS + " FROM room_site_content");
                 ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    RoomSiteContent content = toRoomContent(rs);
                    result.put(content.roomId(), content);
                }
            }
            return result;
        });
    }

    @Override
    public Optional<RoomSiteContent> findRoomContent(int roomId) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT " + ROOM_COLUMNS + " FROM room_site_content WHERE room_id = ?")) {
                statement.setInt(1, roomId);
                try (ResultSet rs = statement.executeQuery()) {
                    return rs.next() ? Optional.of(toRoomContent(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public void saveRoomContent(RoomSiteContent content) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO room_site_content (" + ROOM_COLUMNS + ") "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?) "
                            + "ON DUPLICATE KEY UPDATE display_tag = VALUES(display_tag), "
                            + "beds = VALUES(beds), highlights = VALUES(highlights), "
                            + "amenities = VALUES(amenities), image_path = VALUES(image_path), "
                            + "sort_order = VALUES(sort_order)")) {
                statement.setInt(1, content.roomId());
                statement.setString(2, content.displayTag());
                statement.setString(3, content.beds());
                statement.setString(4, content.highlights());
                statement.setString(5, content.amenities());
                statement.setString(6, content.imagePath());
                statement.setInt(7, content.sortOrder());
                statement.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public List<GalleryItem> gallery() {
        List<GalleryItem> result = new ArrayList<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT " + GALLERY_COLUMNS + " FROM site_gallery "
                            + "ORDER BY sort_order ASC, id ASC");
                 ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(new GalleryItem(
                            rs.getInt("id"),
                            rs.getString("title"),
                            rs.getString("caption"),
                            rs.getString("category"),
                            rs.getString("image_path"),
                            rs.getInt("sort_order"),
                            rs.getBoolean("active")));
                }
            }
            return null;
        });
        return result;
    }

    @Override
    public int insertGallery(String title, String caption, String category, String imagePath,
                             int sortOrder, boolean active) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO site_gallery (title, caption, category, image_path, sort_order, active) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                bindGallery(statement, title, caption, category, imagePath, sortOrder, active);
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new DataAccessException(
                                "The database did not return an id for the gallery item", null);
                    }
                    return keys.getInt(1);
                }
            }
        });
    }

    @Override
    public void updateGallery(int id, String title, String caption, String category,
                              String imagePath, int sortOrder, boolean active) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE site_gallery SET title = ?, caption = ?, category = ?, "
                            + "image_path = ?, sort_order = ?, active = ? WHERE id = ?")) {
                bindGallery(statement, title, caption, category, imagePath, sortOrder, active);
                statement.setInt(7, id);
                statement.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public void deleteGallery(int id) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM site_gallery WHERE id = ?")) {
                statement.setInt(1, id);
                statement.executeUpdate();
            }
            return null;
        });
    }

    private static void bindGallery(PreparedStatement statement, String title, String caption,
                                    String category, String imagePath, int sortOrder,
                                    boolean active) throws SQLException {
        statement.setString(1, title);
        statement.setString(2, caption);
        statement.setString(3, category);
        statement.setString(4, imagePath);
        statement.setInt(5, sortOrder);
        statement.setBoolean(6, active);
    }

    private static RoomSiteContent toRoomContent(ResultSet rs) throws SQLException {
        return new RoomSiteContent(
                rs.getInt("room_id"),
                rs.getString("display_tag"),
                rs.getString("beds"),
                rs.getString("highlights"),
                rs.getString("amenities"),
                rs.getString("image_path"),
                rs.getInt("sort_order"));
    }
}
