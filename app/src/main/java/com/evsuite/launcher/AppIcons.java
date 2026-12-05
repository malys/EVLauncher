package com.evsuite.launcher;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;

import androidx.annotation.Nullable;

import java.util.Map;

/**
 * Gives every app on the launcher the suite's icon shape, so EVSuite and car apps read as
 * one row (DESIGN.md § Iconography).
 *
 * <p>Known car apps get a glyph drawn by tools/icon-gen.mjs. EVSuite apps already wear the
 * suite tile and keep their own icon. Any other app keeps its own icon, shrunk onto the same
 * charcoal tile: the frame is uniform and the app stays recognisable.
 */
final class AppIcons {
    private static final Map<String, Integer> GLYPHS = new AppIconTable();

    /** Margin around a foreign icon on the tile, as a fraction of the tile side. */
    private static final float FOREIGN_INSET = 0.14f;

    private AppIcons() {
    }

    /** Null only when {@code original} is null: an app that is not installed has no icon. */
    @Nullable
    static Drawable of(Context context, String pkg, @Nullable Drawable original) {
        if (original == null || pkg.startsWith("com.evsuite.")) {
            return original;
        }
        Integer glyph = GLYPHS.get(pkg);
        if (glyph != null) {
            return context.getDrawable(glyph);
        }
        return new LayerDrawable(new Drawable[]{
                context.getDrawable(R.drawable.app_icon_tile),
                new InsetDrawable(original, FOREIGN_INSET)});
    }
}
