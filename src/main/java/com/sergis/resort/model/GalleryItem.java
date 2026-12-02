package com.sergis.resort.model;

/**
 * One photo tile in the public gallery.
 *
 * @param imagePath a path relative to the portal's public folder, e.g. {@code uploads/gallery-1.jpg},
 *                  or null when the tile should render as a placeholder
 * @param active    false hides the tile from the website without deleting it
 */
public record GalleryItem(
        int id,
        String title,
        String caption,
        String category,
        String imagePath,
        int sortOrder,
        boolean active) {
}
