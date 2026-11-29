package com.ryuclick.mobile.ui;

import android.os.Build;
import android.view.WindowInsets;

/** Márgenes de las barras del sistema compatibles desde API 26 (pantalla de borde a borde). */
final class Insets {

    private Insets() {
    }

    static int top(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= 30) {
            return insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).top;
        }
        return legacyTop(insets);
    }

    static int bottom(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= 30) {
            return insets.getInsets(WindowInsets.Type.systemBars()).bottom;
        }
        return legacyBottom(insets);
    }

    @SuppressWarnings("deprecation")
    private static int legacyTop(WindowInsets insets) {
        return insets.getSystemWindowInsetTop();
    }

    @SuppressWarnings("deprecation")
    private static int legacyBottom(WindowInsets insets) {
        return insets.getSystemWindowInsetBottom();
    }
}
