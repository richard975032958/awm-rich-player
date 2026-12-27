package com.awm.player;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.util.ArrayList;

public class MainActivity extends Activity {
    private final ArrayList<Uri> tracks = new ArrayList<>();
    private int index = -1;
    private MediaPlayer player;
    private TextView title, status, playButton;
    private Button previous, next;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(0);
        getWindow().setStatusBarColor(0xFF10151D);
        getWindow().setNavigationBarColor(0xFF10151D);
        buildUi();
    }

    private void buildUi() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(24), dp(30), dp(24), dp(28));
        page.setBackgroundColor(0xFF10151D);

        TextView brand = text("AWM", 30, 0xFFF5F7FA, true);
        brand.setGravity(Gravity.CENTER);
        page.addView(brand, matchWrap());
        TextView subtitle = text("YOUR MUSIC. OFFLINE.", 12, 0xFF91A0B2, true);
        subtitle.setGravity(Gravity.CENTER);
        page.addView(subtitle, matchWrap());

        View spacer = new View(this);
        page.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1));
        TextView disc = text("♫", 78, 0xFF49E5B1, false);
        disc.setGravity(Gravity.CENTER);
        page.addView(disc, new LinearLayout.LayoutParams(-1, dp(130)));
        title = text("Choose audio from your phone", 20, 0xFFF5F7FA, true);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        LinearLayout.LayoutParams titleParams = matchWrap(); titleParams.topMargin = dp(20);
        page.addView(title, titleParams);
        status = text("Your audio stays on your device", 14, 0xFF91A0B2, false);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams = matchWrap(); statusParams.topMargin = dp(8);
        page.addView(status, statusParams);

        Button choose = button("＋   Choose audio", true);
        LinearLayout.LayoutParams chooseParams = matchWrap(); chooseParams.topMargin = dp(34);
        page.addView(choose, chooseParams);
        choose.setOnClickListener(v -> openPicker());

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        previous = button("|◀", false); next = button("▶|", false);
        playButton = text("▶", 28, 0xFF10151D, true);
        playButton.setGravity(Gravity.CENTER);
        playButton.setBackground(round(0xFF49E5B1, 100));
        LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(dp(68), dp(68));
        playLp.setMargins(dp(24), 0, dp(24), 0);
        controls.addView(previous, new LinearLayout.LayoutParams(dp(54), dp(54)));
        controls.addView(playButton, playLp);
        controls.addView(next, new LinearLayout.LayoutParams(dp(54), dp(54)));
        LinearLayout.LayoutParams controlsLp = matchWrap(); controlsLp.topMargin = dp(24);
        page.addView(controls, controlsLp);
        previous.setOnClickListener(v -> playAt(index - 1));
        next.setOnClickListener(v -> playAt(index + 1));
        playButton.setOnClickListener(v -> toggle());
        View bottom = new View(this); page.addView(bottom, new LinearLayout.LayoutParams(1, 0, 1));
        setContentView(page);
        updateControls();
    }

    private void openPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(intent, 7);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 7 || result != RESULT_OK || data == null) return;
        stopPlayer(); tracks.clear();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) tracks.add(data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) tracks.add(data.getData());
        if (!tracks.isEmpty()) playAt(0);
    }

    private void playAt(int requested) {
        if (tracks.isEmpty()) return;
        index = (requested + tracks.size()) % tracks.size();
        stopPlayer();
        try {
            player = new MediaPlayer();
            player.setDataSource(this, tracks.get(index));
            player.setOnPreparedListener(mp -> { mp.start(); updateControls(); });
            player.setOnCompletionListener(mp -> playAt(index + 1));
            player.setOnErrorListener((mp, what, extra) -> { Toast.makeText(this, "Could not play this audio file", Toast.LENGTH_SHORT).show(); return true; });
            title.setText(fileName(tracks.get(index)));
            status.setText((index + 1) + " of " + tracks.size());
            player.prepareAsync(); updateControls();
        } catch (IOException | IllegalStateException e) {
            Toast.makeText(this, "Could not open this audio file", Toast.LENGTH_SHORT).show();
            updateControls();
        }
    }

    private void toggle() {
        if (player == null) { if (!tracks.isEmpty()) playAt(index < 0 ? 0 : index); else openPicker(); return; }
        try { if (player.isPlaying()) player.pause(); else player.start(); } catch (IllegalStateException ignored) { }
        updateControls();
    }
    private void stopPlayer() { if (player != null) { try { player.release(); } catch (Exception ignored) { } player = null; } }
    private void updateControls() {
        boolean has = !tracks.isEmpty();
        if (playButton != null) playButton.setText(player != null && safePlaying() ? "Ⅱ" : "▶");
        if (previous != null) { previous.setEnabled(has); next.setEnabled(has); }
    }
    private boolean safePlaying() { try { return player != null && player.isPlaying(); } catch (IllegalStateException e) { return false; } }
    private String fileName(Uri uri) {
        String result = uri.getLastPathSegment();
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) { int col = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (col >= 0) result = c.getString(col); }
        } catch (Exception ignored) { }
        return result == null ? "Audio" : result;
    }
    @Override protected void onDestroy() { stopPlayer(); super.onDestroy(); }
    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density + 0.5f); }
    private LinearLayout.LayoutParams matchWrap() { return new LinearLayout.LayoutParams(-1, -2); }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(null, 1); return t;
    }
    private Button button(String label, boolean primary) {
        Button b = new Button(this); b.setText(label); b.setTextSize(15); b.setAllCaps(false);
        b.setTextColor(primary ? 0xFF10151D : 0xFFF5F7FA);
        b.setBackground(round(primary ? 0xFF49E5B1 : 0xFF202A36, 20));
        return b;
    }
    private android.graphics.drawable.GradientDrawable round(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
}
