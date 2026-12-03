package com.sergis.resort.ui;

import javax.swing.ImageIcon;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.net.URL;

/** Loads the resort logo from the bundled resources and scales it for each window surface. */
public final class Brand {

    private Brand() {
    }

    /** The leaf symbol on its own, for compact marks and window/taskbar icons. */
    public static ImageIcon mark(int size) {
        return icon("/images/logo-mark.png", size, null);
    }

    /** The leaf drawn as a solid ink silhouette, so it reads on a light tile. */
    public static ImageIcon mark(int size, Color tint) {
        return icon("/images/logo-mark.png", size, tint);
    }

    /** The full SERGI HOTEL lockup, where there is room to show it. */
    public static ImageIcon logo(int size) {
        return icon("/images/logo-full.png", size, null);
    }

    public static Image appIcon() {
        return mark(64).getImage();
    }

    private static ImageIcon icon(String path, int size, Color tint) {
        URL url = Brand.class.getResource(path);
        if (url == null) {
            throw new IllegalStateException("Missing logo resource: " + path);
        }
        Image image = new ImageIcon(url).getImage();
        if (tint != null) {
            int width = image.getWidth(null);
            int height = image.getHeight(null);
            BufferedImage solid = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = solid.createGraphics();
            try {
                g.drawImage(image, 0, 0, null);
                g.setComposite(AlphaComposite.SrcIn);
                g.setColor(tint);
                g.fillRect(0, 0, width, height);
            } finally {
                g.dispose();
            }
            image = solid;
        }
        return new ImageIcon(image.getScaledInstance(size, size, Image.SCALE_SMOOTH));
    }
}
