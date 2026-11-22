package com.glasslauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/** An app icon with its name underneath. */
final class IconView extends TextView {
    Bitmap icon;

    IconView(Context c, boolean showLabel, int sp, boolean bold, int colour, String label, Bitmap icon, int iconPx) {
        super(c);
        this.icon = icon;
        float d = c.getResources().getDisplayMetrics().density;
        setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        setSingleLine(true);
        setEllipsize(TextUtils.TruncateAt.END);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        setTextColor(colour);
        setTypeface(null, bold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        setShadowLayer(3 * d, 0, 1 * d, 0xAA000000);
        setIncludeFontPadding(false);
        setText(showLabel ? label : "");
        setContentDescription(label);
        BitmapDrawable bd = new BitmapDrawable(c.getResources(), icon);
        bd.setBounds(0, 0, iconPx, iconPx);
        setCompoundDrawables(null, bd, null, null);
        setCompoundDrawablePadding(Math.round(showLabel ? 4 * d : 0));
        setPadding(Math.round(2 * d), Math.round(showLabel ? 6 * d : 10 * d), Math.round(2 * d), Math.round(2 * d));
        setClickable(true);
        setLongClickable(true);
    }
}
