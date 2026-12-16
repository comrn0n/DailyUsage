package com.dailyusage;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

/** Armazena e aplica as preferências visuais do widget. */
final class WidgetPrefs {

    private static final String PREFS = "widget_style";

    static final String KEY_BG_COLOR = "bg_color";
    static final String KEY_BG_ALPHA = "bg_alpha";
    static final String KEY_TEXT_COLOR = "text_color";
    static final String KEY_ACCENT_COLOR = "accent_color";
    static final String KEY_FONT = "font_style";
    static final String KEY_TEXT_SCALE = "text_scale";

    static final int FONT_DEFAULT = 0;
    static final int FONT_LIGHT = 1;
    static final int FONT_BOLD = 2;
    static final int FONT_CONDENSED = 3;
    static final int FONT_SERIF = 4;
    static final int FONT_MONO = 5;

    static final int SCALE_SMALL = 0;
    static final int SCALE_MEDIUM = 1;
    static final int SCALE_LARGE = 2;

    static final int[] BG_PALETTE = {
        0xFF171A2E, // Índigo escuro (padrão)
        0xFF0A0B10, // Preto OLED
        0xFF1E242E, // Grafite
        0xFF28193D, // Roxo profundo
        0xFF0E2238, // Azul marinho
        0xFF102820, // Verde floresta
        0xFF331524, // Vinho
        0xFFF4F6FB  // Claro
    };

    static final int[] TEXT_PALETTE = {
        0xFFFFFFFF, // Branco
        0xFFE2E8F0, // Gelo
        0xFFA5B4FC, // Lavanda
        0xFFBAE6FD, // Azul claro
        0xFFA7F3D0, // Menta claro
        0xFF141A2B  // Escuro (para fundo claro)
    };

    static final int[] ACCENT_PALETTE = {
        0xFF7C7CFF, // Índigo
        0xFF38BDF8, // Ciano
        0xFF34D399, // Menta
        0xFFF472B6, // Rosa
        0xFFFB923C, // Laranja
        0xFFFACC15, // Amarelo
        0xFFFFFFFF  // Branco
    };

    final int bgColor;
    final int bgAlpha; // 0..255
    final int textColor;
    final int accentColor;
    final int fontStyle;
    final int textScale;

    private WidgetPrefs(int bgColor, int bgAlpha, int textColor, int accentColor, int fontStyle, int textScale) {
        this.bgColor = bgColor;
        this.bgAlpha = bgAlpha;
        this.textColor = textColor;
        this.accentColor = accentColor;
        this.fontStyle = fontStyle;
        this.textScale = textScale;
    }

    static WidgetPrefs load(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return new WidgetPrefs(
            p.getInt(KEY_BG_COLOR, BG_PALETTE[0]),
            p.getInt(KEY_BG_ALPHA, 240),
            p.getInt(KEY_TEXT_COLOR, TEXT_PALETTE[0]),
            p.getInt(KEY_ACCENT_COLOR, ACCENT_PALETTE[0]),
            p.getInt(KEY_FONT, FONT_DEFAULT),
            p.getInt(KEY_TEXT_SCALE, SCALE_MEDIUM)
        );
    }

    static void saveInt(Context ctx, String key, int value) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(key, value).apply();
    }

    int secondaryTextColor() {
        return withAlpha(textColor, 175);
    }

    int pillBgColor() {
        boolean light = isLightColor(bgColor);
        return light ? withAlpha(0xFF000000, 18) : withAlpha(0xFFFFFFFF, 22);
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
                ss.setSpan(new TypefaceSpan("sans-serif-light"), 0, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case FONT_BOLD:
                ss.setSpan(new StyleSpan(Typeface.BOLD), 0, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                break;
            case FONT_CONDENSED:
                ss.setSpan(new TypefaceSpan("sans-serif-condensed"), 0, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
            case FONT_LIGHT: return Typeface.create("sans-serif-light", Typeface.NORMAL);
            case FONT_BOLD: return Typeface.create("sans-serif", Typeface.BOLD);
            case FONT_CONDENSED: return Typeface.create("sans-serif-condensed", Typeface.NORMAL);
            case FONT_SERIF: return Typeface.SERIF;
            case FONT_MONO: return Typeface.MONOSPACE;
            default: return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        }
    }

    Bitmap createProgressBitmap(int progress, int max) {
        int w = 240;
        int h = 12;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float r = h / 2f;

        p.setColor(withAlpha(textColor, 40));
        c.drawRoundRect(new RectF(0, 0, w, h), r, r, p);

        float ratio = max > 0 ? Math.max(0f, Math.min(1f, (float) progress / max)) : 0f;
        float fillW = w * ratio;
        if (fillW > 2f) {
            p.setColor(accentColor);
            c.drawRoundRect(new RectF(0, 0, Math.max(fillW, h), h), r, r, p);
        }
        return bmp;
    }

    static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    static boolean isLightColor(int color) {
        double lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0;
        return lum > 0.65;
    }
}
