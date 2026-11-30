package com.sergis.resort.ui;

/**
 * A screen that reloads its data when the user switches to its tab. Without this, data
 * added by another terminal (or by a demo seed) would only appear after pressing Refresh,
 * and some screens have no Refresh button at all.
 */
public interface Refreshable {

    void onShown();
}
