package com.tksport.app.presentation.common;

import com.tksport.app.R;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputLayout;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public class UiKitActivity extends AppCompatActivity {
    private boolean notificationRead;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_ui_kit);
        TextInputLayout email = findViewById(R.id.demo_email_layout);
        email.setError(getString(R.string.ui_email_error));
        for (int id : new int[]{R.id.ui_primary, R.id.ui_secondary, R.id.ui_text}) {
            findViewById(id).setOnClickListener(view ->
                Snackbar.make(view, R.string.ui_clicked,
                    Snackbar.LENGTH_SHORT).show());
        }
        findViewById(R.id.session_join).setOnClickListener(view ->
            Snackbar.make(view, R.string.ui_clicked, Snackbar.LENGTH_SHORT).show());
        findViewById(R.id.product_add_cart).setOnClickListener(view ->
            Snackbar.make(view, R.string.ui_cart_added, Snackbar.LENGTH_SHORT).show());
        findViewById(R.id.product_buy).setOnClickListener(view ->
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.ui_buy_preview)
                .setMessage(R.string.ui_buy_detail)
                .setPositiveButton(R.string.ui_close, null).show());
        notificationRead = savedInstanceState != null && savedInstanceState.getBoolean("notification_read");
        renderNotification();
        findViewById(R.id.notification_read).setOnClickListener(view -> {
            notificationRead = true;
            renderNotification();
        });
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }
    private void renderNotification() {
        android.widget.TextView status = findViewById(R.id.notification_status);
        status.setText(notificationRead ? R.string.ui_read : R.string.ui_unread);
        findViewById(R.id.notification_read).setEnabled(!notificationRead);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putBoolean("notification_read", notificationRead);
        super.onSaveInstanceState(outState);
    }
}
