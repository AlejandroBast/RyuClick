package com.ryuclick.mobile.ui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ActivityNotFoundException;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.format.DateUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;
import com.ryuclick.mobile.R;
import com.ryuclick.mobile.gestures.GestureRecognizer;
import com.ryuclick.mobile.session.RecentDevices;
import com.ryuclick.protocol.ProtocolLimits;
import com.ryuclick.protocol.client.PhoneClient;
import com.ryuclick.protocol.client.PhoneSession;
import com.ryuclick.protocol.enums.Button;
import com.ryuclick.protocol.enums.ButtonAction;
import com.ryuclick.protocol.security.PairingInfo;
import com.ryuclick.protocol.update.AppVersion;
import com.ryuclick.protocol.update.ReleaseInfo;
import com.ryuclick.protocol.update.UpdateChecker;
import com.ryuclick.protocol.update.UpdateSchedule;
import com.ryuclick.protocol.validation.IncompatibleVersionException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pantalla principal del cliente Android (diseño del usuario): página Inicio, página Touchpad con
 * modo pantalla completa y barra inferior. Conecta con el PC mediante {@link PhoneClient}.
 */
public final class MainActivity extends Activity implements PhoneSession.Listener {

    private static final int SCAN_REQUEST = 1;
    private static final int LOCAL_NETWORK_REQUEST = 2;
    /** Permiso de red local obligatorio desde Android 17 (API 37). */
    private static final String ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK";

    private enum Page { HOME, TOUCHPAD }

    private PhoneClient client;
    private AppVersion appVersion;
    private UpdateChecker updateChecker;
    private UpdateSchedule updateSchedule;
    private ReleaseInfo pendingRelease;
    private final ExecutorService updateExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable hourlyUpdateCheck = new Runnable() {
        @Override
        public void run() {
            checkUpdatesIfDue();
            mainHandler.postDelayed(this, UpdateSchedule.POLL_INTERVAL_MS);
        }
    };
    private GestureRecognizer recognizer;
    private Haptics haptics;
    private RecentDevices recents;

    private Page page = Page.HOME;
    private boolean fullscreen;
    private boolean connected;
    private boolean connecting;
    private String pcName;
    private String pcHost;
    private PairingInfo waitingForPermission;

    private View root;
    private View pageHome;
    private View pageTouchpad;
    private View bottomNav;
    private TextView homeStatus;
    private TextView pcNameView;
    private TextView statusText;
    private View statusDot;
    private TouchSurfaceView surface;
    private ImageButton precisionButton;
    private ImageButton fullscreenButton;
    private View scrollButton;
    private LinearLayout recentList;
    private TextView recentEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        recents = new RecentDevices(this);
        client = new PhoneClient(phoneName(), this);
        float density = getResources().getDisplayMetrics().density;
        haptics = new Haptics(this);
        haptics.setEnabled(getSharedPreferences(TOUCHPAD_PREFS, MODE_PRIVATE).getBoolean(KEY_VIBRATION, true));
        recognizer = new GestureRecognizer(new GestureRecognizer.Output() {
            @Override
            public void move(int dx, int dy) {
                client.session().addMotion(dx, dy);
            }

            @Override
            public void wheel(int delta) {
                client.session().addWheel(delta);
            }

            @Override
            public void button(Button button, ButtonAction action) {
                client.session().button(button, action);
            }

            @Override
            public void feedback(GestureRecognizer.Feedback kind) {
                haptics.play(kind);
            }
        }, density);
        recognizer.setSensitivity(loadSensitivityPercent() / 100f);

        bindViews();
        setupUpdates();
        applyInsets();
        setupBackHandling();
        renderRecents();
        renderConnection();
        showPage(Page.HOME);
    }

    // ---- Vistas ----

    private void bindViews() {
        root = findViewById(R.id.root);
        pageHome = findViewById(R.id.page_home);
        pageTouchpad = findViewById(R.id.page_touchpad);
        bottomNav = findViewById(R.id.bottom_nav);
        homeStatus = findViewById(R.id.home_status);
        pcNameView = findViewById(R.id.pc_name);
        statusText = findViewById(R.id.status_text);
        statusDot = findViewById(R.id.status_dot);
        surface = findViewById(R.id.touch_surface);
        precisionButton = findViewById(R.id.button_precision);
        fullscreenButton = findViewById(R.id.button_fullscreen);
        scrollButton = findViewById(R.id.button_scroll);
        recentList = findViewById(R.id.recent_list);
        recentEmpty = findViewById(R.id.recent_empty);

        TextView brand = findViewById(R.id.brand);
        SpannableStringBuilder name = new SpannableStringBuilder("RyuClick");
        name.setSpan(new ForegroundColorSpan(getColor(R.color.text)), 0, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        name.setSpan(new ForegroundColorSpan(getColor(R.color.primary)), 3, 8, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        brand.setText(name);

        findViewById(R.id.nav_home).setOnClickListener(v -> showPage(Page.HOME));
        findViewById(R.id.nav_touchpad).setOnClickListener(v -> showPage(Page.TOUCHPAD));
        findViewById(R.id.button_scan).setOnClickListener(v -> startScan());
        findViewById(R.id.button_code).setOnClickListener(v -> showCodeDialog());
        findViewById(R.id.button_settings).setOnClickListener(v -> showSettings());
        findViewById(R.id.button_back).setOnClickListener(v -> onBack());
        findViewById(R.id.button_more).setOnClickListener(this::showMoreMenu);
        fullscreenButton.setOnClickListener(v -> setFullscreen(!fullscreen));
        precisionButton.setOnClickListener(v -> {
            recognizer.setPrecision(!recognizer.isPrecision());
            precisionButton.setActivated(recognizer.isPrecision());
            precisionButton.setContentDescription(getString(R.string.precision)
                    + (recognizer.isPrecision() ? ": activada" : ": desactivada"));
        });
        scrollButton.setOnClickListener(v -> {
            recognizer.setScrollMode(!recognizer.isScrollMode());
            scrollButton.setActivated(recognizer.isScrollMode());
        });
        bindHoldButton(findViewById(R.id.button_left), Button.LEFT);
        bindHoldButton(findViewById(R.id.button_right), Button.RIGHT);
        surface.setRecognizer(recognizer);
    }

    /** L y R funcionan como botones físicos: pulsar baja, soltar sube (permite arrastrar). */
    private void bindHoldButton(View view, Button button) {
        view.setOnTouchListener((v, e) -> {
            if (!connected) {
                return false;
            }
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    haptics.play(GestureRecognizer.Feedback.CLICK);
                    client.session().button(button, ButtonAction.DOWN);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    client.session().button(button, ButtonAction.UP);
                    return true;
                default:
                    return true;
            }
        });
        // Solo para lectores de pantalla (el toque físico ya lo gestiona el listener de arriba y no
        // llama a performClick, para no duplicar el clic): pulsar y soltar.
        view.setOnClickListener(v -> {
            if (connected) {
                client.session().button(button, ButtonAction.DOWN);
                client.session().button(button, ButtonAction.UP);
            }
        });
    }

    private void applyInsets() {
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = fullscreen ? 0 : Insets.top(insets);
            int bottom = fullscreen ? 0 : Insets.bottom(insets);
            v.setPadding(0, top, 0, bottom);
            return insets;
        });
    }

    private void showPage(Page target) {
        page = target;
        pageHome.setVisibility(target == Page.HOME ? View.VISIBLE : View.GONE);
        pageTouchpad.setVisibility(target == Page.TOUCHPAD ? View.VISIBLE : View.GONE);
        int active = getColor(R.color.primary);
        int idle = getColor(R.color.text_muted);
        ((ImageView) findViewById(R.id.nav_home_icon)).setColorFilter(target == Page.HOME ? active : idle);
        ((TextView) findViewById(R.id.nav_home_label)).setTextColor(target == Page.HOME ? active : idle);
        ((TextView) findViewById(R.id.nav_home_label)).setTypeface(null,
                target == Page.HOME ? Typeface.BOLD : Typeface.NORMAL);
        ((ImageView) findViewById(R.id.nav_touchpad_icon)).setColorFilter(target == Page.TOUCHPAD ? active : idle);
        ((TextView) findViewById(R.id.nav_touchpad_label)).setTextColor(target == Page.TOUCHPAD ? active : idle);
        ((TextView) findViewById(R.id.nav_touchpad_label)).setTypeface(null,
                target == Page.TOUCHPAD ? Typeface.BOLD : Typeface.NORMAL);
        findViewById(R.id.nav_home).setSelected(target == Page.HOME);
        findViewById(R.id.nav_touchpad).setSelected(target == Page.TOUCHPAD);
        if (target == Page.HOME && fullscreen) {
            setFullscreen(false);
        }
        updateKeepScreenOn();
    }

    /** Pantalla completa del diseño: sin barra inferior ni barras del sistema y controles compactos. */
    private void setFullscreen(boolean enabled) {
        fullscreen = enabled;
        bottomNav.setVisibility(enabled ? View.GONE : View.VISIBLE);
        fullscreenButton.setImageResource(enabled ? R.drawable.ic_fullscreen_exit : R.drawable.ic_fullscreen);
        fullscreenButton.setContentDescription(getString(enabled ? R.string.exit_fullscreen : R.string.fullscreen));
        int captions = enabled ? View.GONE : View.VISIBLE;
        findViewById(R.id.caption_left).setVisibility(captions);
        findViewById(R.id.caption_scroll).setVisibility(captions);
        findViewById(R.id.caption_right).setVisibility(captions);
        View controls = findViewById(R.id.controls);
        controls.getLayoutParams().height = dp(enabled ? 62 : 88);
        controls.requestLayout();
        View title = findViewById(R.id.title_block);
        ((LinearLayout) title).setGravity(enabled ? Gravity.CENTER_HORIZONTAL : Gravity.START);
        pcNameView.setTextSize(enabled ? 20 : 24);

        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                if (enabled) {
                    controller.hide(WindowInsets.Type.systemBars());
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                } else {
                    controller.show(WindowInsets.Type.systemBars());
                }
            }
        }
        root.requestApplyInsets();
    }

    private void updateKeepScreenOn() {
        if (connected && page == Page.TOUCHPAD) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    // ---- Conexión ----

    private void startScan() {
        startActivityForResult(new Intent(this, ScanActivity.class), SCAN_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == SCAN_REQUEST && resultCode == RESULT_OK && data != null) {
            connectWithCode(data.getStringExtra(ScanActivity.EXTRA_TEXT));
        }
    }

    private void showCodeDialog() {
        EditText input = new EditText(this);
        input.setHint(R.string.enter_code_hint);
        input.setTextColor(getColor(R.color.text));
        input.setHintTextColor(getColor(R.color.text_muted));
        input.setBackgroundResource(R.drawable.bg_input);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setSingleLine(true);
        // Sin autocorrección ni sugerencias: alterarían la clave del código.
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        if (clipboard != null && clipboard.hasPrimaryClip()) {
            ClipData clip = clipboard.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) {
                CharSequence text = clip.getItemAt(0).getText();
                if (text != null && text.toString().startsWith(PairingInfo.SCHEME + "://")) {
                    input.setText(text);
                }
            }
        }
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(22), dp(8), dp(22), 0);
        box.addView(input, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle(R.string.enter_code)
                .setView(box)
                .setPositiveButton(R.string.connect,
                        (d, w) -> connectWithCode(input.getText().toString().replaceAll("\\s+", "")))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void connectWithCode(String text) {
        PairingInfo info;
        try {
            info = PairingInfo.parse(text);
        } catch (IncompatibleVersionException e) {
            showHomeStatus("La versión de RyuClick del PC no es compatible con esta app; actualiza ambas.", true);
            return;
        } catch (IllegalArgumentException e) {
            showHomeStatus(capitalize(e.getMessage()) + ".", true);
            return;
        }
        if (connecting || connected) {
            client.disconnect();
            try {
                client.awaitIdle(1500);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        if (Build.VERSION.SDK_INT >= 37
                && checkSelfPermission(ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
            waitingForPermission = info;
            requestPermissions(new String[] {ACCESS_LOCAL_NETWORK}, LOCAL_NETWORK_REQUEST);
            return;
        }
        connect(info);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == LOCAL_NETWORK_REQUEST) {
            PairingInfo info = waitingForPermission;
            waitingForPermission = null;
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED && info != null) {
                connect(info);
            } else {
                showHomeStatus(getString(R.string.local_network_denied), true);
            }
        }
    }

    private void connect(PairingInfo info) {
        connecting = true;
        pcHost = info.host();
        showHomeStatus("Conectando con " + info.host() + "…", false);
        client.connect(info);
    }

    private void showMoreMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, R.string.disconnect).setEnabled(connected || connecting);
        menu.getMenu().add(0, 2, 1, R.string.precision).setCheckable(true).setChecked(recognizer.isPrecision());
        menu.getMenu().add(0, 3, 2, R.string.sensitivity_menu);
        if (haptics.isAvailable()) {
            menu.getMenu().add(0, 4, 3, R.string.vibration).setCheckable(true).setChecked(haptics.isEnabled());
        }
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                client.disconnect();
            } else if (item.getItemId() == 2) {
                precisionButton.performClick();
            } else if (item.getItemId() == 3) {
                showSensitivity();
            } else if (item.getItemId() == 4) {
                haptics.setEnabled(!haptics.isEnabled());
                getSharedPreferences(TOUCHPAD_PREFS, MODE_PRIVATE).edit()
                        .putBoolean(KEY_VIBRATION, haptics.isEnabled()).apply();
                if (haptics.isEnabled()) {
                    haptics.play(GestureRecognizer.Feedback.CLICK);
                }
            }
            return true;
        });
        menu.show();
    }

    // ---- Sensibilidad del cursor ----

    static final int SENSITIVITY_MIN_PCT = 25;
    static final int SENSITIVITY_MAX_PCT = 300;
    static final int SENSITIVITY_STEP_PCT = 5;
    private static final String TOUCHPAD_PREFS = "touchpad";
    private static final String KEY_SENSITIVITY = "sensitivity_pct";
    private static final String KEY_VIBRATION = "vibration";

    private int loadSensitivityPercent() {
        int pct = getSharedPreferences(TOUCHPAD_PREFS, MODE_PRIVATE).getInt(KEY_SENSITIVITY, 100);
        return Math.max(SENSITIVITY_MIN_PCT, Math.min(SENSITIVITY_MAX_PCT, pct));
    }

    /** Barra de 25 % a 300 % con botones − / + . Se aplica al instante y se guarda para la próxima vez. */
    private void showSensitivity() {
        float dp = getResources().getDisplayMetrics().density;
        int pad = (int) (20 * dp);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, (int) (8 * dp), pad, 0);

        LinearLayout ends = new LinearLayout(this);
        TextView slow = new TextView(this);
        slow.setText(R.string.sensitivity_slow);
        slow.setTextColor(getColor(R.color.text_muted));
        TextView fast = new TextView(this);
        fast.setText(R.string.sensitivity_fast);
        fast.setTextColor(getColor(R.color.text_muted));
        fast.setGravity(Gravity.END);
        ends.addView(slow, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        ends.addView(fast, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        root.addView(ends);

        SeekBar bar = new SeekBar(this);
        bar.setMax((SENSITIVITY_MAX_PCT - SENSITIVITY_MIN_PCT) / SENSITIVITY_STEP_PCT);
        bar.setContentDescription(getString(R.string.sensitivity));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        barParams.topMargin = (int) (6 * dp);
        barParams.bottomMargin = (int) (10 * dp);
        root.addView(bar, barParams);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        android.widget.Button minus = new android.widget.Button(this);
        minus.setText("−");
        minus.setContentDescription(getString(R.string.sensitivity_less));
        TextView value = new TextView(this);
        value.setTextColor(getColor(R.color.text));
        value.setTextSize(22);
        value.setTypeface(Typeface.DEFAULT_BOLD);
        value.setGravity(Gravity.CENTER);
        value.setMinWidth((int) (96 * dp));
        android.widget.Button plus = new android.widget.Button(this);
        plus.setText("+");
        plus.setContentDescription(getString(R.string.sensitivity_more));
        styleStepButton(minus, dp);
        styleStepButton(plus, dp);
        LinearLayout.LayoutParams step = new LinearLayout.LayoutParams((int) (64 * dp), (int) (48 * dp));
        row.addView(minus, step);
        row.addView(value);
        row.addView(plus, step);
        root.addView(row);

        Runnable[] apply = new Runnable[1];
        apply[0] = () -> {
            int pct = SENSITIVITY_MIN_PCT + bar.getProgress() * SENSITIVITY_STEP_PCT;
            value.setText(getString(R.string.sensitivity_value, pct));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                bar.setStateDescription(getString(R.string.sensitivity_value, pct));
            }
            minus.setEnabled(pct > SENSITIVITY_MIN_PCT);
            plus.setEnabled(pct < SENSITIVITY_MAX_PCT);
            recognizer.setSensitivity(pct / 100f);
            getSharedPreferences(TOUCHPAD_PREFS, MODE_PRIVATE).edit().putInt(KEY_SENSITIVITY, pct).apply();
        };
        bar.setProgress((loadSensitivityPercent() - SENSITIVITY_MIN_PCT) / SENSITIVITY_STEP_PCT);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                apply[0].run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        minus.setOnClickListener(v -> bar.setProgress(bar.getProgress() - 1));
        plus.setOnClickListener(v -> bar.setProgress(bar.getProgress() + 1));
        apply[0].run();

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.sensitivity)
                .setView(root)
                .setPositiveButton(R.string.done, null)
                .setNeutralButton(R.string.sensitivity_reset, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(
                v -> bar.setProgress((100 - SENSITIVITY_MIN_PCT) / SENSITIVITY_STEP_PCT)));
        dialog.show();
    }

    /** Botón − / + con el borde neón del diseño. */
    private void styleStepButton(android.widget.Button button, float dp) {
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setColor(getColor(R.color.surface_dark));
        shape.setCornerRadius(14 * dp);
        shape.setStroke((int) (1.5f * dp), getColor(R.color.primary));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x40FF00AA), shape, null));
        button.setTextColor(getColor(R.color.primary_hover));
        button.setTextSize(24);
        button.setPadding(0, 0, 0, 0);
        button.setStateListAnimator(null);
    }

    // ---- Avisos del cliente (hilo de red) ----

    @Override
    public void onConnected(String name) {
        runOnUiThread(() -> {
            connecting = false;
            connected = true;
            pcName = name;
            recents.recordConnection(name, pcHost == null ? "" : pcHost, System.currentTimeMillis());
            hideHomeStatus();
            renderRecents();
            renderConnection();
            statusText.setText("Conectado · — ms");
            showPage(Page.TOUCHPAD);
        });
    }

    @Override
    public void onLatency(int millis) {
        runOnUiThread(() -> {
            if (connected) {
                statusText.setText("Conectado · " + millis + " ms");
            }
        });
    }

    @Override
    public void onClosed(String message, boolean byUser) {
        runOnUiThread(() -> {
            boolean wasConnected = connected;
            connecting = false;
            connected = false;
            recognizer.cancel();
            renderConnection();
            if (byUser) {
                hideHomeStatus();
            } else {
                showHomeStatus(capitalize(message) + ".", true);
            }
            if (wasConnected && page == Page.TOUCHPAD && !byUser) {
                // Se queda en el touchpad mostrando "Sin conexión"; el aviso está en Inicio.
                statusText.setText(capitalize(message));
            }
        });
    }

    private void renderConnection() {
        surface.setConnected(connected);
        statusDot.setBackgroundResource(connected ? R.drawable.dot_success : R.drawable.dot_muted);
        pcNameView.setText(connected && pcName != null ? pcName : getString(R.string.not_connected));
        if (!connected) {
            statusText.setText("Desconectado");
            if (fullscreen) {
                setFullscreen(false);
            }
        }
        float alpha = connected ? 1f : 0.45f;
        findViewById(R.id.controls).setAlpha(alpha);
        precisionButton.setAlpha(alpha);
        updateKeepScreenOn();
    }

    private void showHomeStatus(String text, boolean error) {
        homeStatus.setVisibility(View.VISIBLE);
        homeStatus.setText(text);
        homeStatus.setTextColor(getColor(error ? R.color.error : R.color.text_muted));
    }

    private void hideHomeStatus() {
        homeStatus.setVisibility(View.GONE);
    }

    // ---- Recientes y ajustes ----

    private void renderRecents() {
        recentList.removeAllViews();
        List<RecentDevices.Entry> entries = recents.list();
        recentEmpty.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
        for (RecentDevices.Entry entry : entries) {
            recentList.addView(recentItem(entry));
        }
    }

    private View recentItem(RecentDevices.Entry entry) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_card);
        row.setPadding(dp(16), dp(12), dp(8), dp(12));
        row.setClickable(true);
        row.setFocusable(true);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = dp(10);
        row.setLayoutParams(rowParams);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_monitor);
        icon.setColorFilter(getColor(R.color.primary_hover));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, 0, 0);
        TextView name = new TextView(this);
        name.setText(entry.name);
        name.setTextColor(getColor(R.color.text));
        name.setTextSize(17);
        TextView detail = new TextView(this);
        String when = DateUtils.isToday(entry.lastConnectedMs)
                ? "Hoy"
                : DateUtils.getRelativeTimeSpanString(entry.lastConnectedMs).toString();
        detail.setText((entry.host.isEmpty() ? "" : entry.host + " · ") + "Última conexión: " + when);
        detail.setTextColor(getColor(R.color.text_muted));
        detail.setTextSize(13);
        texts.addView(name);
        texts.addView(detail);
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton star = new ImageButton(this);
        star.setImageResource(R.drawable.ic_star);
        star.setColorFilter(getColor(entry.favorite ? R.color.primary : R.color.text_muted));
        star.setBackgroundResource(R.drawable.bg_icon_button);
        star.setPadding(dp(10), dp(10), dp(10), dp(10));
        star.setScaleType(ImageView.ScaleType.FIT_CENTER);
        star.setContentDescription(entry.favorite ? "Quitar de favoritos" : "Marcar como favorito");
        star.setOnClickListener(v -> {
            recents.toggleFavorite(entry.name);
            renderRecents();
        });
        row.addView(star, new LinearLayout.LayoutParams(dp(48), dp(48)));

        row.setContentDescription(entry.name + ", " + detail.getText());
        // Historial: reconectar exige un QR nuevo (RF-020).
        row.setOnClickListener(v -> {
            showHomeStatus("Para conectar con " + entry.name + ", escanea el código QR nuevo que muestra el PC.",
                    false);
            startScan();
        });
        return row;
    }

    private void showSettings() {
        new AlertDialog.Builder(this)
                .setTitle("RyuClick " + appVersion)
                .setMessage("Your touch. Your control.\n\n"
                        + "Controla tu PC por la red local, sin Internet ni nube. "
                        + "La conexión va cifrada con DTLS y cada código QR sirve una sola vez.\n\n"
                        + "El historial solo guarda nombre, IP y fecha; nunca claves.")
                .setPositiveButton("Cerrar", null)
                .setNegativeButton(R.string.update_check, (d, w) -> checkUpdatesNow())
                .setNeutralButton("Borrar historial", (d, w) -> {
                    recents.clear();
                    renderRecents();
                })
                .show();
    }

    // ---- Actualizaciones ----

    /** Revisa versiones nuevas en GitHub al abrir (si pasó un día) y cada hora mientras está abierta. */
    private void setupUpdates() {
        String version = "0.0.0";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
            // No ocurre: es nuestro propio paquete.
        }
        appVersion = AppVersion.parse(version);
        updateChecker = new UpdateChecker("RyuClick-Android", appVersion);
        SharedPreferences prefs = getSharedPreferences("updates", MODE_PRIVATE);
        updateSchedule = new UpdateSchedule(updateChecker, appVersion, new UpdateSchedule.Store() {
            @Override
            public long lastCheckMs() {
                return prefs.getLong("lastCheckMs", 0);
            }

            @Override
            public void setLastCheckMs(long value) {
                prefs.edit().putLong("lastCheckMs", value).apply();
            }

            @Override
            public String dismissedVersion() {
                return prefs.getString("dismissedVersion", null);
            }

            @Override
            public void setDismissedVersion(String v) {
                prefs.edit().putString("dismissedVersion", v).apply();
            }
        });
        findViewById(R.id.update_download).setOnClickListener(v -> {
            if (pendingRelease != null) {
                openReleasePage(pendingRelease);
            }
        });
        findViewById(R.id.update_later).setOnClickListener(v -> {
            if (pendingRelease != null) {
                ReleaseInfo r = pendingRelease;
                updateExecutor.execute(() -> updateSchedule.dismiss(r));
            }
            showUpdateBanner(null);
        });
    }

    private void checkUpdatesIfDue() {
        updateExecutor.execute(() -> updateSchedule.checkIfDue(System.currentTimeMillis(),
                release -> runOnUiThread(() -> showUpdateBanner(release))));
    }

    private void checkUpdatesNow() {
        Toast.makeText(this, R.string.update_checking, Toast.LENGTH_SHORT).show();
        updateExecutor.execute(() -> {
            try {
                Optional<ReleaseInfo> found = updateChecker.newerThan(appVersion);
                runOnUiThread(() -> {
                    if (found.isPresent()) {
                        showUpdateBanner(found.get());
                        showPage(Page.HOME);
                    } else {
                        Toast.makeText(this, getString(R.string.update_none, appVersion.toString()),
                                Toast.LENGTH_LONG).show();
                    }
                });
            } catch (IOException | RuntimeException e) {
                runOnUiThread(() -> Toast.makeText(this, R.string.update_failed, Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showUpdateBanner(ReleaseInfo release) {
        pendingRelease = release;
        View banner = findViewById(R.id.update_banner);
        banner.setVisibility(release == null ? View.GONE : View.VISIBLE);
        if (release != null) {
            ((TextView) findViewById(R.id.update_text)).setText(
                    getString(R.string.update_available, release.version().toString()));
        }
    }

    /** Abre la página de la release en el navegador, solo si es del repositorio oficial. */
    private void openReleasePage(ReleaseInfo release) {
        if (!release.pageUrl().startsWith(UpdateChecker.TRUSTED_PAGE_PREFIX)) {
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl())));
        } catch (ActivityNotFoundException e) {
            showHomeStatus("No hay un navegador para abrir la descarga.", true);
        }
    }

    // ---- Ciclo de vida ----

    @Override
    protected void onResume() {
        super.onResume();
        mainHandler.removeCallbacks(hourlyUpdateCheck);
        mainHandler.post(hourlyUpdateCheck);
    }

    private void setupBackHandling() {
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBack);
        }
    }

    /**
     * Solo para Android 8 a 12 (API 26-32). Desde API 33 el gesto atrás llega por el
     * OnBackInvokedCallback registrado en {@link #setupBackHandling()}.
     */
    @Override
    @SuppressWarnings("deprecation")
    @android.annotation.SuppressLint("GestureBackNavigation")
    public void onBackPressed() {
        onBack();
    }

    /** Atrás: sale de pantalla completa, después vuelve a Inicio y por último cierra la app. */
    private void onBack() {
        if (fullscreen) {
            setFullscreen(false);
        } else if (page == Page.TOUCHPAD) {
            showPage(Page.HOME);
        } else {
            moveTaskToBack(true);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        mainHandler.removeCallbacks(hourlyUpdateCheck);
        // Nunca dejar un botón pulsado si la app pasa a segundo plano.
        recognizer.cancel();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            client.close();
        }
        updateExecutor.shutdownNow();
    }

    // ---- Utilidades ----

    private String phoneName() {
        String name = Settings.Global.getString(getContentResolver(), Settings.Global.DEVICE_NAME);
        if (name == null || name.isBlank()) {
            name = Build.MODEL;
        }
        while (name.getBytes(StandardCharsets.UTF_8).length > ProtocolLimits.MAX_NAME_BYTES) {
            name = name.substring(0, name.length() - 1);
        }
        return name.isBlank() ? "Teléfono" : name;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static String capitalize(String text) {
        return text == null || text.isEmpty() ? "" : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
