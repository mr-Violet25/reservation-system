package com.sergis.resort.service;

import com.sergis.resort.model.GalleryItem;
import com.sergis.resort.model.RoomSiteContent;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Persistence for the public website's copy, room listings and gallery. */
public interface WebsiteRepository {

    /** Every site content row, keyed by {@code content_key}. */
    Map<String, String> content();

    /** Inserts or updates each key in one batch. */
    void saveContent(Map<String, String> values);

    /** Website listing per room id; rooms without a row are simply absent. */
    Map<Integer, RoomSiteContent> roomContent();

    Optional<RoomSiteContent> findRoomContent(int roomId);

    void saveRoomContent(RoomSiteContent content);

    /** All gallery tiles, active or not, in display order. */
    List<GalleryItem> gallery();

    int insertGallery(String title, String caption, String category, String imagePath,
                      int sortOrder, boolean active);

    void updateGallery(int id, String title, String caption, String category, String imagePath,
                       int sortOrder, boolean active);

    void deleteGallery(int id);
}
