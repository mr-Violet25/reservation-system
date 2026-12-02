package com.sergis.resort.ui;

import javax.swing.ImageIcon;
import java.awt.Image;
import java.net.URL;

/** Loads the resort logo from the bundled resources and scales it for each window surface. */
public final class Brand {

    private Brand() {
    }

    /** The leaf symbol on its own, for compact marks and window/taskbar icons. */
    public static ImageIcon mark(int size) {
        return icon("/images/logo-mark.png", size);
    }

    /** The full SERGI HOTEL lockup, where there is room to show it. */
    public static ImageIcon logo(int size) {
        return icon("/images/logo-full.png", size);
    }

    public static Image appIcon() {
        return mark(64).getImage();
    }

    private static ImageIcon icon(String path, int size) {
        URL url = Brand.class.getResource(path);
        if (url == null) {
            throw new IllegalStateException("Missing logo resource: " + path);
        }
        Image image = new ImageIcon(url).getImage()
                .getScaledInstance(size, size, Image.SCALE_SMOOTH);
        return new ImageIcon(image);
    }
}
