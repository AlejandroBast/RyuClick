package com.ryuclick.mobile.ui;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;
import com.ryuclick.protocol.ProtocolVersion;

/** Pantalla inicial provisional del cliente Android. */
public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView text = new TextView(this);
        text.setText("RyuClick · protocolo v" + ProtocolVersion.CURRENT);
        text.setTextColor(Color.parseColor("#F8F5FF"));
        text.setBackgroundColor(Color.parseColor("#0D0A12"));
        text.setGravity(Gravity.CENTER);
        setContentView(text);
    }
}
