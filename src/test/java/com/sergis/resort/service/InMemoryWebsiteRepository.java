package com.sergis.resort.service;

import com.sergis.resort.model.GalleryItem;
import com.sergis.resort.model.RoomSiteContent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** In-memory replacement for the website tables, used by the service tests. */
final class InMemoryWebsiteRepository implements WebsiteRepository {

    private final Map<String, String> content = new LinkedHashMap<>();
    private final Map<Integer, RoomSiteContent> roomContent = new LinkedHashMap<>();
    private final List<GalleryItem> gallery = new ArrayList<>();
    private int nextGalleryId = 1;

    void seedContent(String key, String value) {
        content.put(key, value);
    }

    void seedRoomContent(RoomSiteContent value) {
        roomContent.put(value.roomId(), value);
    }

    void seedGallery(GalleryItem item) {
        gallery.add(item);
        nextGalleryId = Math.max(nextGalleryId, item.id() + 1);
    }

    @Override
    public Map<String, String> content() {
        return new LinkedHashMap<>(content);
    }

    @Override
    public void saveContent(Map<String, String> values) {
        content.putAll(values);
    }

    @Override
    public Map<Integer, RoomSiteContent> roomContent() {
        return new LinkedHashMap<>(roomContent);
    }

    @Override
    public Optional<RoomSiteContent> findRoomContent(int roomId) {
        return Optional.ofNullable(roomContent.get(roomId));
    }

    @Override
    public void saveRoomContent(RoomSiteContent value) {
        roomContent.put(value.roomId(), value);
    }

    @Override
    public List<GalleryItem> gallery() {
        return List.copyOf(gallery);
    }

    @Override
    public int insertGallery(String title, String caption, String category, String imagePath,
                             int sortOrder, boolean active) {
        int id = nextGalleryId++;
        gallery.add(new GalleryItem(id, title, caption, category, imagePath, sortOrder, active));
        return id;
    }

    @Override
    public void updateGallery(int id, String title, String caption, String category,
                              String imagePath, int sortOrder, boolean active) {
        for (int i = 0; i < gallery.size(); i++) {
            if (gallery.get(i).id() == id) {
                gallery.set(i, new GalleryItem(id, title, caption, category, imagePath,
                        sortOrder, active));
                return;
            }
        }
    }

    @Override
    public void deleteGallery(int id) {
        gallery.removeIf(item -> item.id() == id);
    }
}
