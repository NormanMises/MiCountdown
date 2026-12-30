package studio.mises.countdown;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

public class MainActivity extends Activity {
    private static final int CALENDAR_PERMISSION_REQUEST = 1;
    private static final String CHECK_UPDATE = "检查更新";

    private View listScroll;
    private LinearLayout list;
    private TextView message;
    private Button primary;
    private Button update;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        drawBehindSystemBars();

        listScroll = findViewById(R.id.list_scroll);
        listScroll.setClipToOutline(true); // Rows scroll under the rounded corners.
        list = findViewById(R.id.list);
        message = findViewById(R.id.message);
        primary = findViewById(R.id.primary);
        update = findViewById(R.id.update);
        showUpdate(null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        checkForUpdate();
    }

    private void refresh() {
        CountdownWidget.refresh(this);
        if (!CountdownWidget.hasCalendarPermission(this)) {
            // Names the option to pick: "while in use" would leave the widget
            // unable to read the calendar.
            showMessage(null);
            showPrimary("始终允许读取日历", this::requestCalendar);
            return;
        }

        boolean onHomeScreen = AppWidgetManager.getInstance(this)
                .getAppWidgetIds(new ComponentName(this, CountdownWidget.class)).length > 0;
        if (onHomeScreen) {
            primary.setVisibility(View.GONE);
        } else {
            showPrimary("添加到桌面", this::pinWidget);
        }

        CountdownWidget.WORKER.execute(() -> {
            LocalDate today = LocalDate.now();
            List<CalendarData.Occurrence> all = load(today);
            runOnUiThread(() -> show(all, today));
        });
    }

    /** Every upcoming countdown, or null when the calendar cannot be read. */
    private List<CalendarData.Occurrence> load(LocalDate today) {
        try {
            return CalendarData.upcoming(getContentResolver(), today, ZoneId.systemDefault());
        } catch (RuntimeException error) {
            Log.w("MiCountdown", "Calendar read failed", error);
            return null;
        }
    }

    private void show(List<CalendarData.Occurrence> all, LocalDate today) {
        if (all == null || all.isEmpty()) {
            showMessage(all == null ? "读取失败" : "暂无倒数日");
            return;
        }
        list.removeAllViews();
        for (CalendarData.Occurrence occurrence : all) {
            // The nearest day stands out by size alone.
            boolean nearest = occurrence.date().equals(all.get(0).date());
            View row = getLayoutInflater().inflate(
                    nearest ? R.layout.item_nearest : R.layout.item_countdown, list, false);
            ((TextView) row.findViewById(R.id.row_title)).setText(occurrence.title());
            ((TextView) row.findViewById(R.id.row_date))
                    .setText(CountdownWidget.formatDate(occurrence.date(), today));
            ((TextView) row.findViewById(R.id.row_days))
                    .setText(formatDays(ChronoUnit.DAYS.between(today, occurrence.date())));
            list.addView(row);
        }
        message.setVisibility(View.GONE);
        listScroll.setVisibility(View.VISIBLE);
    }

    private void showMessage(String text) {
        message.setText(text);
        message.setVisibility(View.VISIBLE);
        listScroll.setVisibility(View.GONE);
    }

    private CharSequence formatDays(long remaining) {
        boolean today = remaining == 0;
        String number = today ? "" : Long.toString(remaining);
        SpannableString days = new SpannableString(today ? "今天" : number + "\u00a0天");
        int unit = number.length();
        days.setSpan(new RelativeSizeSpan(today ? 0.77f : 0.5f), unit, days.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        days.setSpan(new ForegroundColorSpan(
                        getColor(today ? R.color.widget_accent : R.color.widget_secondary)),
                unit, days.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return days;
    }

    private void showPrimary(String label, Runnable action) {
        primary.setText(label);
        primary.setOnClickListener(view -> action.run());
        primary.setVisibility(View.VISIBLE);
    }

    private void requestCalendar() {
        requestPermissions(new String[]{Manifest.permission.READ_CALENDAR},
                CALENDAR_PERMISSION_REQUEST);
    }

    private void pinWidget() {
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        if (manager.isRequestPinAppWidgetSupported()) {
            manager.requestPinAppWidget(new ComponentName(this, CountdownWidget.class), null, null);
        } else {
            Toast.makeText(this, "请从桌面小部件列表添加", Toast.LENGTH_LONG).show();
        }
    }

    /** Runs on its own thread so a slow network never delays widget rendering. */
    private void checkForUpdate() {
        new Thread(() -> {
            UpdateChecker.Release release = UpdateChecker.newerRelease(getApplicationContext());
            runOnUiThread(() -> {
                // Leave the label alone while a manual check is reporting its result.
                if (release != null || CHECK_UPDATE.contentEquals(update.getText())) {
                    showUpdate(release);
                }
            });
        }, "update-check").start();
    }

    private void checkForUpdateNow() {
        update.setEnabled(false);
        update.setText("检查中");
        new Thread(() -> {
            UpdateChecker.Release release = null;
            String result = "已是最新";
            try {
                release = UpdateChecker.newerRelease(getApplicationContext(), true);
            } catch (IOException error) {
                result = "检查失败";
            }
            UpdateChecker.Release newer = release;
            String label = result;
            runOnUiThread(() -> {
                showUpdate(newer);
                if (newer == null) {
                    update.setText(label);
                    update.postDelayed(() -> {
                        if (label.contentEquals(update.getText())) {
                            update.setText(CHECK_UPDATE);
                        }
                    }, 2000);
                }
            });
        }, "update-check").start();
    }

    /** One button for both: check for an update, or download the one found. */
    private void showUpdate(UpdateChecker.Release release) {
        update.setEnabled(true);
        if (release == null) {
            update.setText(CHECK_UPDATE);
            update.setTextColor(getColor(R.color.widget_secondary));
            update.setOnClickListener(view -> checkForUpdateNow());
        } else {
            update.setText("更新到 " + release.version());
            update.setTextColor(getColor(R.color.widget_accent));
            update.setOnClickListener(view -> openLink(release.downloadUrl()));
        }
    }

    private void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, "没有可用的浏览器", Toast.LENGTH_LONG).show();
        }
    }

    @SuppressWarnings("deprecation")
    private void drawBehindSystemBars() {
        View root = findViewById(R.id.root);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        int left = root.getPaddingLeft();
        int top = root.getPaddingTop();
        int right = root.getPaddingRight();
        int bottom = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int insetLeft;
            int insetTop;
            int insetRight;
            int insetBottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                insetLeft = bars.left;
                insetTop = bars.top;
                insetRight = bars.right;
                insetBottom = bars.bottom;
            } else {
                insetLeft = insets.getSystemWindowInsetLeft();
                insetTop = insets.getSystemWindowInsetTop();
                insetRight = insets.getSystemWindowInsetRight();
                insetBottom = insets.getSystemWindowInsetBottom();
            }
            view.setPadding(left + insetLeft, top + insetTop,
                    right + insetRight, bottom + insetBottom);
            return insets;
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == CALENDAR_PERMISSION_REQUEST) {
            refresh();
        }
    }
}
