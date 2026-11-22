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

    IconView(Context c, LPrefs.Look look, String label, Bitmap icon, int iconPx) {
        super(c);
        this.icon = icon;
        float d = c.getResources().getDisplayMetrics().density;
        setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        setSingleLine(true);
        setEllipsize(TextUtils.TruncateAt.END);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, look.labelSp);
        setTextColor(look.labelCol);
        setShadowLayer(3 * d, 0, 1 * d, 0xAA000000);
        setIncludeFontPadding(false);
        setText(look.labels ? label : "");
        setContentDescription(label);
        BitmapDrawable bd = new BitmapDrawable(c.getResources(), icon);
        bd.setBounds(0, 0, iconPx, iconPx);
        setCompoundDrawables(null, bd, null, null);
        setCompoundDrawablePadding(Math.round(4 * d));
        setPadding(Math.round(2 * d), Math.round(6 * d), Math.round(2 * d), Math.round(2 * d));
        setClickable(true);
        setLongClickable(true);
    }
}
