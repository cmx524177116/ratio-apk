package com.chen.ratiomonitor;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private TextView tvRatio, tvSignal, tvDetail, tvStatus;
    private EditText etLow, etHigh;
    private Switch swMonitor;
    private SharedPreferences sp;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean pageVisible = false;

    private final Runnable autoRefresh = new Runnable() {
        @Override
        public void run() {
            if (pageVisible) {
                refreshNow(true);
                handler.postDelayed(this, 60000);
            }
        }
    };

    public static class QuoteData {
        public double cyb;
        public double hl;
        public double etfCyb;
        public double etfHl;
        public String timeStr;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sp = getSharedPreferences("ratio_cfg", MODE_PRIVATE);

        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
            }
        }

        buildUI();
        loadSaved();

        if (swMonitor.isChecked()) {
            scheduleAlarm(this, 30 * 60 * 1000L);
        }
        refreshNow(false);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void buildUI() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(24));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("策略B：创业板指 ÷ 中证红利");
        title.setTextSize(18);
        title.setTextColor(Color.parseColor("#1f3b57"));
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("默认：≤0.332 买/持 创业板ETF(159915)；≥0.665 买/持 红利低波100ETF(515100)");
        sub.setTextSize(12);
        sub.setTextColor(Color.parseColor("#666666"));
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(4), 0, dp(10));
        root.addView(sub);

        tvRatio = new TextView(this);
        tvRatio.setText("--");
        tvRatio.setTextSize(42);
        tvRatio.setTextColor(Color.parseColor("#1a73e8"));
        tvRatio.setGravity(Gravity.CENTER);
        root.addView(tvRatio);

        tvSignal = new TextView(this);
        tvSignal.setText("加载中...");
        tvSignal.setTextSize(15);
        tvSignal.setGravity(Gravity.CENTER);
        tvSignal.setPadding(dp(10), dp(8), dp(10), dp(8));
        tvSignal.setBackgroundColor(Color.parseColor("#e8f0fe"));
        root.addView(tvSignal);

        tvDetail = new TextView(this);
        tvDetail.setText("创业板指 -- ÷ 中证红利 --\nETF：159915 -- | 515100 --");
        tvDetail.setTextSize(13);
        tvDetail.setTextColor(Color.parseColor("#444444"));
        tvDetail.setGravity(Gravity.CENTER);
        tvDetail.setPadding(0, dp(10), 0, dp(10));
        root.addView(tvDetail);

        LinearLayout thRow = new LinearLayout(this);
        thRow.setOrientation(LinearLayout.HORIZONTAL);
        thRow.setPadding(0, dp(8), 0, dp(8));

        TextView l1 = new TextView(this);
        l1.setText("低阈值 ");
        thRow.addView(l1);

        etLow = new EditText(this);
        etLow.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etLow.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        thRow.addView(etLow);

        TextView l2 = new TextView(this);
        l2.setText(" 高阈值 ");
        thRow.addView(l2);

        etHigh = new EditText(this);
        etHigh.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etHigh.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        thRow.addView(etHigh);

        root.addView(thRow);

        Button btnApply = new Button(this);
        btnApply.setText("应用阈值并立即刷新");
        btnApply.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                applyThresholds();
            }
        });
        root.addView(btnApply);

        swMonitor = new Switch(this);
        swMonitor.setText("开启后台监控（约每30分钟检查，触发发通知）");
        root.addView(swMonitor);

        Button btnTest = new Button(this);
        btnTest.setText("测试通知（验证手机能否弹提醒）");
        btnTest.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MonitorReceiver.sendNotification(
                        MainActivity.this,
                        "测试通知",
                        "如果看到这条消息，说明手机通知功能正常"
                );
            }
        });
        root.addView(btnTest);

        tvStatus = new TextView(this);
        tvStatus.setText("准备就绪");
        tvStatus.setTextSize(12);
        tvStatus.setTextColor(Color.parseColor("#777777"));
        tvStatus.setPadding(0, dp(8), 0, 0);
        root.addView(tvStatus);

        setContentView(scroll);

        swMonitor.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                SharedPreferences.Editor ed = sp.edit();
                ed.putBoolean("monitor_enabled", isChecked);
                ed.apply();
                if (isChecked) {
                    scheduleAlarm(MainActivity.this, 10 * 1000L);
                    tvStatus.setText("已开启后台监控；请允许通知，并把本App设为“不受电池优化限制”");
                } else {
                    cancelAlarm(MainActivity.this);
                    tvStatus.setText("已关闭后台监控");
                }
            }
        });
    }

    private void loadSaved() {
        etLow.setText(String.valueOf(sp.getFloat("low_thresh", 0.332f)));
        etHigh.setText(String.valueOf(sp.getFloat("high_thresh", 0.665f)));
        boolean enabled = sp.getBoolean("monitor_enabled", false);
        swMonitor.setChecked(enabled);
    }

    private void applyThresholds() {
        try {
            float low = Float.parseFloat(etLow.getText().toString().trim());
            float high = Float.parseFloat(etHigh.getText().toString().trim());
            if (low >= high) {
                Toast.makeText(this, "低阈值必须小于高阈值", Toast.LENGTH_SHORT).show();
                return;
            }
            SharedPreferences.Editor ed = sp.edit();
            ed.putFloat("low_thresh", low);
            ed.putFloat("high_thresh", high);
            ed.apply();
            refreshNow(false);
        } catch (Exception e) {
            Toast.makeText(this, "阈值格式不正确", Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshNow(final boolean silent) {
        if (!silent) tvStatus.setText("正在获取最新行情...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final QuoteData q = fetchQuotes();
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            applyQuotes(q);
                            tvStatus.setText("刷新成功：" + q.timeStr + "（打开页面期间每60秒自动刷新）");
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!silent) tvStatus.setText("刷新失败：" + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    private void applyQuotes(QuoteData q) {
        float low;
        float high;
        try {
            low = Float.parseFloat(etLow.getText().toString().trim());
            high = Float.parseFloat(etHigh.getText().toString().trim());
        } catch (Exception e) {
            low = sp.getFloat("low_thresh", 0.332f);
            high = sp.getFloat("high_thresh", 0.665f);
        }

        double ratio = q.cyb / q.hl;
        tvRatio.setText(String.format(Locale.getDefault(), "%.4f", ratio));

        if (ratio <= low) {
            tvRatio.setTextColor(Color.parseColor("#137333"));
            tvSignal.setText("信号：≤" + low + " → 买/持 创业板ETF(159915)");
            tvSignal.setBackgroundColor(Color.parseColor("#e6f4ea"));
        } else if (ratio >= high) {
            tvRatio.setTextColor(Color.parseColor("#c5221f"));
            tvSignal.setText("信号：≥" + high + " → 买/持 红利低波100ETF(515100)");
            tvSignal.setBackgroundColor(Color.parseColor("#fce8e6"));
        } else {
            tvRatio.setTextColor(Color.parseColor("#1a73e8"));
            tvSignal.setText("信号：中间区间 → 维持当前持仓不动");
            tvSignal.setBackgroundColor(Color.parseColor("#e8f0fe"));
        }

        tvDetail.setText(String.format(
                Locale.getDefault(),
                "创业板指 %.2f ÷ 中证红利 %.2f\n创业板ETF(159915) %.3f | 红利低波100ETF(515100) %.3f",
                q.cyb, q.hl, q.etfCyb, q.etfHl
        ));
    }

    public static QuoteData fetchQuotes() throws Exception {
        String urlStr = "http://qt.gtimg.cn/q=sz399006,sh000922,sz159915,sh515100";
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0");

        int code = conn.getResponseCode();
        if (code != 200) throw new RuntimeException("HTTP " + code);

        InputStream is = conn.getInputStream();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int len;
        while ((len = is.read(buf)) != -1) bos.write(buf, 0, len);
        is.close();
        conn.disconnect();

        String text = new String(bos.toByteArray(), "GBK");

        QuoteData q = new QuoteData();
        q.cyb = parsePrice(text, "sz399006");
        q.hl = parsePrice(text, "sh000922");
        q.etfCyb = parsePrice(text, "sz159915");
        q.etfHl = parsePrice(text, "sh515100");
        if (q.cyb <= 0 || q.hl <= 0) throw new RuntimeException("未能解析指数价格");
        q.timeStr = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date());
        return q;
    }

    public static double parsePrice(String text, String code) {
        String key = "v_" + code + "=\"";
        int idx = text.indexOf(key);
        if (idx < 0) return 0;
        int start = idx + key.length();
        int end = text.indexOf("\"", start);
        if (end < 0) return 0;
        String content = text.substring(start, end);
        String[] parts = content.split("~");
        if (parts.length <= 3) return 0;
        try {
            return Double.parseDouble(parts[3].trim());
        } catch (Exception e) {
            return 0;
        }
    }

    public static void scheduleAlarm(Context context, long delayMs) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(context, MonitorReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(context, 1001, i, flags);
        long trigger = System.currentTimeMillis() + delayMs;
        if (Build.VERSION.SDK_INT >= 23) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
        } else {
            am.set(AlarmManager.RTC_WAKEUP, trigger, pi);
        }
    }

    public static void cancelAlarm(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent i = new Intent(context, MonitorReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(context, 1001, i, flags);
        am.cancel(pi);
    }

    @Override
    protected void onResume() {
        super.onResume();
        pageVisible = true;
        handler.removeCallbacks(autoRefresh);
        handler.postDelayed(autoRefresh, 60000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        pageVisible = false;
        handler.removeCallbacks(autoRefresh);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(autoRefresh);
    }
}