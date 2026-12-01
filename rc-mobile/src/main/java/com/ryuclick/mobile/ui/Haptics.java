package com.ryuclick.mobile.ui;

import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import com.ryuclick.mobile.gestures.GestureRecognizer.Feedback;

/**
 * Convierte las sensaciones de los gestos en vibraciones muy cortas: un grano fino al mover el
 * cursor, una muesca por cada paso de rueda y un golpe seco en los clics.
 *
 * <p>Usa las primitivas hápticas del teléfono cuando las tiene (Android 11+, motores de buena
 * calidad), los efectos predefinidos en Android 10 y un pulso corto en los anteriores. Limita la
 * frecuencia: con un deslizamiento rápido los toques se funden en una textura en vez de un zumbido.
 */
final class Haptics {

    /** Separación mínima entre toques de textura y de muesca (ms). */
    static final long TEXTURE_MIN_GAP_MS = 28;
    static final long NOTCH_MIN_GAP_MS = 18;

    private final Vibrator vibrator;
    private final VibrationEffect texture;
    private final VibrationEffect notch;
    private final VibrationEffect click;
    private boolean enabled = true;
    private long lastTickAt;

    Haptics(Context context) {
        Vibrator v;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager manager = context.getSystemService(VibratorManager.class);
            v = manager == null ? null : manager.getDefaultVibrator();
        } else {
            v = context.getSystemService(Vibrator.class);
        }
        vibrator = v != null && v.hasVibrator() ? v : null;
        texture = build(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.55f, 0, 6, 40);
        notch = build(VibrationEffect.Composition.PRIMITIVE_TICK, 0.8f, 0, 10, 110);
        click = build(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 1, 18, 200);
    }

    boolean isAvailable() {
        return vibrator != null;
    }

    boolean isEnabled() {
        return enabled;
    }

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    void play(Feedback kind) {
        if (!enabled || vibrator == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        switch (kind) {
            case TEXTURE:
                if (now - lastTickAt < TEXTURE_MIN_GAP_MS) {
                    return;
                }
                lastTickAt = now;
                vibrator.vibrate(texture);
                break;
            case NOTCH:
                if (now - lastTickAt < NOTCH_MIN_GAP_MS) {
                    return;
                }
                lastTickAt = now;
                vibrator.vibrate(notch);
                break;
            case CLICK:
            default:
                lastTickAt = now;
                vibrator.vibrate(click);
                break;
        }
    }

    /**
     * @param primitive  primitiva háptica (Android 11+)
     * @param scale      intensidad de la primitiva, de 0 a 1
     * @param predefined 0 = EFFECT_TICK, 1 = EFFECT_CLICK (Android 10)
     * @param pulseMs    duración del pulso de respaldo (Android 8-9)
     * @param amplitude  amplitud del pulso de respaldo, de 1 a 255
     */
    private VibrationEffect build(int primitive, float scale, int predefined, long pulseMs, int amplitude) {
        if (vibrator != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                && vibrator.areAllPrimitivesSupported(primitive)) {
            return VibrationEffect.startComposition().addPrimitive(primitive, scale).compose();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return VibrationEffect.createPredefined(
                    predefined == 1 ? VibrationEffect.EFFECT_CLICK : VibrationEffect.EFFECT_TICK);
        }
        boolean amplitudeControl = vibrator != null && vibrator.hasAmplitudeControl();
        return VibrationEffect.createOneShot(pulseMs, amplitudeControl ? amplitude : VibrationEffect.DEFAULT_AMPLITUDE);
    }
}
