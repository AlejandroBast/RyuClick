package com.ryuclick.mobile.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.ResultPoint;
import com.journeyapps.barcodescanner.BarcodeCallback;
import com.journeyapps.barcodescanner.BarcodeResult;
import com.journeyapps.barcodescanner.BarcodeView;
import com.journeyapps.barcodescanner.DefaultDecoderFactory;
import com.ryuclick.mobile.R;
import java.util.Collections;
import java.util.List;

/**
 * Lee el QR del PC con la cámara (RF-002). Usa ZXing en el propio teléfono: no depende de servicios
 * externos. Devuelve el texto leído en {@link #EXTRA_TEXT}.
 */
public final class ScanActivity extends Activity {

    public static final String EXTRA_TEXT = "com.ryuclick.mobile.QR_TEXT";
    private static final int CAMERA_REQUEST = 10;

    private BarcodeView barcodeView;
    private TextView hint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_scan);
        barcodeView = findViewById(R.id.barcode_view);
        hint = findViewById(R.id.scan_hint);
        barcodeView.setDecoderFactory(new DefaultDecoderFactory(Collections.singletonList(BarcodeFormat.QR_CODE)));
        findViewById(R.id.scan_back).setOnClickListener(v -> finish());

        View header = findViewById(R.id.scan_header);
        int basePadding = header.getPaddingTop();
        header.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(v.getPaddingLeft(), basePadding + Insets.top(insets), v.getPaddingRight(),
                    v.getPaddingBottom());
            return insets;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startScanning();
        } else {
            requestPermissions(new String[] {Manifest.permission.CAMERA}, CAMERA_REQUEST);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        barcodeView.pause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == CAMERA_REQUEST) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                startScanning();
            } else {
                hint.setText(R.string.camera_denied);
            }
        }
    }

    private void startScanning() {
        barcodeView.resume();
        barcodeView.decodeSingle(new BarcodeCallback() {
            @Override
            public void barcodeResult(BarcodeResult result) {
                setResult(RESULT_OK, new Intent().putExtra(EXTRA_TEXT, result.getText()));
                finish();
            }

            @Override
            public void possibleResultPoints(List<ResultPoint> points) {
                // Sin marcas de puntos: el recuadro neón basta.
            }
        });
    }
}
