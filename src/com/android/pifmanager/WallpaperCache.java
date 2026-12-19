package com.android.pifmanager;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import java.io.File;
import java.io.FileOutputStream;

/**
 * The home wallpaper as a half-size bitmap, cached in the app's files so the first frame can draw it at
 * once. Reading it needs READ_WALLPAPER_INTERNAL or all-files access (MANAGE_EXTERNAL_STORAGE); without
 * either, or with a live wallpaper, everything returns null and the app shows the system wallpaper instead.
 */
final class WallpaperCache {
    private WallpaperCache() {}

    private static File file(Context ctx) {
        return new File(ctx.getFilesDir(), "wallpaper.jpg");
    }

    private static File sigFile(Context ctx) {
        return new File(ctx.getFilesDir(), "wallpaper.sig");
    }

    /**
     * A cheap fingerprint of the current home wallpaper: its three main colours. Android hands these out
     * without any permission and they change whenever the wallpaper does, so a changed wallpaper is caught
     * without decoding it.
     */
    static String signature(Context ctx) {
        WallpaperManager wm = WallpaperManager.getInstance(ctx);
        // the wallpaper id goes up on every set, so it also catches a re-crop of the same picture, which
        // can keep the same colours; it may be refused without READ_WALLPAPER_INTERNAL
        String id;
        try {
            id = String.valueOf(wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM));
        } catch (SecurityException e) {
            id = "-";
        }
        WallpaperColors c = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
        if (c == null) return id + ":none";
        return id + ":" + argb(c.getPrimaryColor()) + "," + argb(c.getSecondaryColor()) + ","
                + argb(c.getTertiaryColor());
    }

    private static String argb(Color c) {
        return c == null ? "-" : Integer.toHexString(c.toArgb());
    }

    /**
     * The cached copy if it still matches the current wallpaper. A stale copy is deleted, never shown: the
     * caller reads the new wallpaper instead (or falls back to the system one if it cannot).
     */
    static synchronized Bitmap cached(Context ctx) {
        File f = file(ctx);
        if (!f.isFile()) return null;
        if (!signature(ctx).equals(readSig(ctx))) {
            f.delete();
            sigFile(ctx).delete();
            return null;
        }
        return BitmapFactory.decodeFile(f.getPath());
    }

    private static String readSig(Context ctx) {
        try {
            return new String(java.nio.file.Files.readAllBytes(sigFile(ctx).toPath())).trim();
        } catch (java.io.IOException e) {
            return "";
        }
    }

    /** Reads the live wallpaper and refreshes the cache. Slow (full-size decode): call off the UI thread. */
    static synchronized Bitmap refresh(Context ctx) {
        try {
            WallpaperManager wm = WallpaperManager.getInstance(ctx);
            if (wm.getWallpaperInfo() != null) { // live wallpaper: no still image to draw
                file(ctx).delete();
                return null;
            }
            String sig = signature(ctx); // taken first: a change during the read just triggers another refresh
            Drawable d = wm.getDrawable(WallpaperManager.FLAG_SYSTEM);
            if (!(d instanceof BitmapDrawable)) return null;
            Bitmap full = ((BitmapDrawable) d).getBitmap();
            // half size: it is drawn blurred, so the detail is never seen and the decode stays fast
            int w = Math.max(1, full.getWidth() / 2);
            int h = Math.max(1, full.getHeight() / 2);
            Bitmap small = Bitmap.createScaledBitmap(full, w, h, true);
            File tmp = new File(ctx.getFilesDir(), "wallpaper.jpg.tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                small.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            if (!tmp.renameTo(file(ctx))) tmp.delete();
            try (FileOutputStream out = new FileOutputStream(sigFile(ctx))) {
                out.write(sig.getBytes());
            }
            return small;
        } catch (SecurityException | OutOfMemoryError | java.io.IOException e) {
            return null; // no permission (or no memory): fall back to the system wallpaper
        }
    }
}
