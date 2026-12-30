package com.dailyusage;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

/** Armazena e aplica as preferências de opacidade e tipografia do widget. */
final class WidgetPrefs {

    private static final String PREFS = "widget_style";

    static final String KEY_BG_ALPHA = "bg_alpha";
    static final String KEY_FONT = "font_style";
    static final String KEY_TEXT_SCALE = "text_scale";

    static final int FONT_DEFAULT = 0;
    static final int FONT_LIGHT = 1;
    static final int FONT_BOLD = 2;
    static final int FONT_ITALIC = 3;
    static final int FONT_SERIF = 4;
    static final int FONT_MONO = 5;

    static final int SCALE_SMALL = 0;
    static final int SCALE_MEDIUM = 1;
    static final int SCALE_LARGE = 2;

    static final int DEFAULT_BG_ALPHA = 217; // 85%
    static final int DEFAULT_TEXT_SCALE = SCALE_LARGE;

    final int bgAlpha; // 0..255
    final int fontStyle;
    final int textScale;

    private WidgetPrefs(int bgAlpha, int fontStyle, int textScale) {
        this.bgAlpha = bgAlpha;
        this.fontStyle = fontStyle;
        this.textScale = textScale;
    }

    static WidgetPrefs load(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return new WidgetPrefs(
            p.getInt(KEY_BG_ALPHA, DEFAULT_BG_ALPHA),
            p.getInt(KEY_FONT, FONT_DEFAULT),
            p.getInt(KEY_TEXT_SCALE, DEFAULT_TEXT_SCALE)
        );
    }

    static void saveInt(Context ctx, String key, int value) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(key, value).apply();
    }

    float scaleFactor() {
        if (textScale == SCALE_SMALL) return 0.86f;
        if (textScale == SCALE_LARGE) return 1.15f;
        return 1.0f;
    }

    CharSequence styledText(CharSequence text) {
        if (text == null || text.length() == 0 || fontStyle == FONT_DEFAULT) return text;
        SpannableString ss = new SpannableString(text);
        int len = ss.length();
        switch (fontStyle) {
            case FONT_LIGHT:
                ss.setSpan(new TypefaceSpan("sans-serif-thin"), 0, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case FONT_BOLD:
                ss.setSpan(new StyleSpan(Typeface.BOLD), 0, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case FONT_ITALIC:
                ss.setSpan(new StyleSpan(Typeface.ITALIC), 0, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case FONT_SERIF:
                ss.setSpan(new TypefaceSpan("serif"), 0, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case FONT_MONO:
                ss.setSpan(new TypefaceSpan("monospace"), 0, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
        }
        return ss;
    }

    Typeface previewTypeface() {
        switch (fontStyle) {
            case FONT_LIGHT:
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    return Typeface.create(Typeface.SANS_SERIF, 200, false);
                }
                return Typeface.create("sans-serif-thin", Typeface.NORMAL);
            case FONT_BOLD:
                return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
            case FONT_ITALIC:
                return Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC);
            case FONT_SERIF:
                return Typeface.SERIF;
            case FONT_MONO:
                return Typeface.MONOSPACE;
            default:
                return Typeface.DEFAULT;
        }
    }
}
