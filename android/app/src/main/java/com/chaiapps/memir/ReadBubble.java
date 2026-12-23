package com.chaiapps.memir;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.List;
import java.util.Locale;

/** The floating "🔊" circle: when text is marked (or a message is copied) in any app, a small circle pops up at the
 *  side of the screen for a few seconds; tapping it opens Studio Chacham and reads the text aloud at once.
 *  It only looks at text-selection events and "copied" messages, and keeps / sends nothing. */
public class ReadBubble extends AccessibilityService {
    static final String ACTION_TEXT = "com.chaiapps.memir.READ_TEXT";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private FrameLayout bubble;   // the circle and its small ✕
    private String picked = null;          // the marked text, when the app tells it; otherwise the clipboard is read on tap
    private long shownAt = 0;
    private final Runnable hide = this::hideBubble;

    @Override protected void onServiceConnected() { wm = (WindowManager) getSystemService(WINDOW_SERVICE); }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null) return;
        CharSequence pkg = e.getPackageName();
        if (pkg != null && pkg.toString().equals(getPackageName())) return;   // not inside our own app
        int t = e.getEventType();
        if (t == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) {
            int a = e.getFromIndex(), b = e.getToIndex();
            if (a < 0 || b < 0 || a == b) return;
            String sel = null;
            try {
                CharSequence all = null;
                AccessibilityNodeInfo n = e.getSource();
                if (n != null) { all = n.getText(); }
                if (all == null) { List<CharSequence> l = e.getText(); if (l != null && !l.isEmpty()) all = l.get(0); }
                if (all != null) { int x = Math.max(0, Math.min(a, b)), y = Math.min(all.length(), Math.max(a, b)); if (y > x) sel = all.subSequence(x, y).toString(); }
            } catch (Exception ex) { }
            if (sel != null && sel.trim().length() >= 2) show(sel.trim());
            return;
        }
        // a tap on a "copy" button or menu item (WhatsApp ⋮ ← העתקה, the copy icon in Gemini / Claude, Chrome's menu…)
        if (t == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            StringBuilder sb = new StringBuilder();
            List<CharSequence> l = e.getText();
            if (l != null) for (CharSequence c : l) if (c != null) sb.append(c).append(' ');
            if (e.getContentDescription() != null) sb.append(e.getContentDescription()).append(' ');
            try { AccessibilityNodeInfo n = e.getSource(); if (n != null) { if (n.getContentDescription() != null) sb.append(n.getContentDescription()).append(' '); if (n.getText() != null && n.getText().length() < 40) sb.append(n.getText()); } } catch (Exception ex) { }
            String s = sb.toString().trim().toLowerCase(Locale.ROOT);
            if (s.length() > 0 && s.length() < 60 && (s.startsWith("העתק") || s.contains("העתקה") || s.equals("copy") || s.startsWith("copy ") || s.contains("copy text") || s.contains("העתק טקסט") || s.contains("העתקת")))
                ui.postDelayed(() -> show(null), 250);   // a moment, so the copy is finished
            return;
        }
        // a "copied" message (WhatsApp, Gemini, the system clipboard popup…)
        if (t == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED || t == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            StringBuilder sb = new StringBuilder();
            List<CharSequence> l = e.getText();
            if (l != null) for (CharSequence c : l) if (c != null) sb.append(c).append(' ');
            if (e.getContentDescription() != null) sb.append(e.getContentDescription());
            String s = sb.toString().toLowerCase(Locale.ROOT);
            if (s.length() > 0 && s.length() < 120 && (s.contains("הועתק") || s.contains("copied") || s.contains("ללוח") || s.contains("clipboard")))
                show(null);
        }
    }

    private void show(String sel) {
        if (!getSharedPreferences("bubble", MODE_PRIVATE).getBoolean("on", true)) return;   // switched off in the app
        ui.post(() -> {
            picked = sel;
            try {
                if (bubble == null) {
                    bubble = new FrameLayout(this);
                    TextView circle = new TextView(this);
                    circle.setText("🔊");
                    circle.setTextSize(26);
                    circle.setGravity(Gravity.CENTER);
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.OVAL);
                    g.setColors(new int[]{0xFF8B6CFF, 0xFF5B3FD9});
                    g.setStroke(dp(3), 0xFFFFFFFF);
                    circle.setBackground(g);
                    circle.setElevation(dp(8));
                    circle.setContentDescription("הקרא לי");
                    FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM | Gravity.END);
                    bubble.addView(circle, cp);
                    // the small ✕ at the corner: closes the circle now, without reading
                    TextView x = new TextView(this);
                    x.setText("✕");
                    x.setTextSize(12);
                    x.setTextColor(0xFFFFFFFF);
                    x.setGravity(Gravity.CENTER);
                    GradientDrawable xg = new GradientDrawable();
                    xg.setShape(GradientDrawable.OVAL);
                    xg.setColor(0xFF3A3550);
                    xg.setStroke(dp(2), 0xFFFFFFFF);
                    x.setBackground(xg);
                    x.setElevation(dp(10));
                    x.setContentDescription("סגור");
                    x.setOnClickListener(v -> hideBubble());
                    bubble.addView(x, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.TOP | Gravity.START));
                    final View win = bubble;
                    circle.setOnTouchListener(new View.OnTouchListener() {
                        float sy; int y0; boolean moved;
                        @Override public boolean onTouch(View v, MotionEvent m) {
                            WindowManager.LayoutParams p = (WindowManager.LayoutParams) win.getLayoutParams();
                            switch (m.getActionMasked()) {
                                case MotionEvent.ACTION_DOWN: sy = m.getRawY(); y0 = p.y; moved = false; ui.removeCallbacks(hide); return true;
                                case MotionEvent.ACTION_MOVE:
                                    if (Math.abs(m.getRawY() - sy) > dp(8)) { moved = true; p.y = y0 + (int) (m.getRawY() - sy); try { wm.updateViewLayout(win, p); } catch (Exception ex) { } }
                                    return true;
                                case MotionEvent.ACTION_UP:
                                    if (!moved) tap(); else ui.postDelayed(hide, 5000);
                                    return true;
                            }
                            return false;
                        }
                    });
                    WindowManager.LayoutParams p = new WindowManager.LayoutParams(dp(70), dp(70),
                            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                            PixelFormat.TRANSLUCENT);
                    p.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
                    p.x = dp(6);
                    p.y = -dp(120);
                    wm.addView(bubble, p);
                    bubble.setScaleX(0.3f); bubble.setScaleY(0.3f);
                    bubble.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
                }
                shownAt = System.currentTimeMillis();
                ui.removeCallbacks(hide);
                ui.postDelayed(hide, 7000);
            } catch (Exception ex) { bubble = null; }
        });
    }

    private void tap() {
        String sel = picked;
        hideBubble();
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (sel != null && !sel.isEmpty()) i.setAction(ACTION_TEXT).putExtra(Intent.EXTRA_TEXT, sel);
        else i.setAction(ReadTile.ACTION);   // read what was copied, once the app has focus
        try { startActivity(i); } catch (Exception ex) { }
    }

    private void hideBubble() {
        ui.removeCallbacks(hide);
        if (bubble != null) { try { wm.removeView(bubble); } catch (Exception ex) { } bubble = null; }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override public void onInterrupt() { hideBubble(); }
    @Override public void onDestroy() { hideBubble(); super.onDestroy(); }
}
