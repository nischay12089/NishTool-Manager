package com.android.pifmanager;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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

    /** The cached copy, or null. Cheap enough for onCreate (a ~640px JPEG). */
    static Bitmap cached(Context ctx) {
        File f = file(ctx);
        return f.isFile() ? BitmapFactory.decodeFile(f.getPath()) : null;
    }

    /** Reads the live wallpaper and refreshes the cache. Slow (full-size decode): call off the UI thread. */
    static Bitmap refresh(Context ctx) {
        try {
            WallpaperManager wm = WallpaperManager.getInstance(ctx);
            if (wm.getWallpaperInfo() != null) { // live wallpaper: no still image to draw
                file(ctx).delete();
                return null;
            }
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
            return small;
        } catch (SecurityException | OutOfMemoryError | java.io.IOException e) {
            return null; // no permission (or no memory): fall back to the system wallpaper
        }
    }
}
