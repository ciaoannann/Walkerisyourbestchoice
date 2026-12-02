package com.walker.smsmail;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private Switch enabled;
    private EditText user, pass, to, host, port;
    private TextView status, log;

    private final SharedPreferences.OnSharedPreferenceChangeListener logListener =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                @Override
                public void onSharedPreferenceChanged(SharedPreferences p, String key) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            refresh();
                        }
                    });
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        Config cfg = Config.load(this);

        status = text(root, "", 14);

        enabled = new Switch(this);
        enabled.setText("啟用簡訊轉寄");
        enabled.setTextSize(16);
        enabled.setChecked(cfg.enabled);
        enabled.setPadding(0, dp(12), 0, dp(12));
        root.addView(enabled);

        user = field(root, "寄件帳號（例如你的 Gmail 地址）", cfg.user,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        pass = field(root, "密碼（Gmail 請填 16 碼「應用程式密碼」）", cfg.pass,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        to = field(root, "收件信箱（多個用逗號分隔）", cfg.to,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        host = field(root, "SMTP 伺服器", cfg.host,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        port = field(root, "連接埠（465 = SSL，587 = STARTTLS）", String.valueOf(cfg.port),
                InputType.TYPE_CLASS_NUMBER);

        button(root, "儲存設定", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (save() != null) toast("已儲存");
            }
        });
        button(root, "儲存並寄一封測試信", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sendTest();
            }
        });

        text(root, "\n讓它在背景不被系統關掉", 16).setTypeface(Typeface.DEFAULT_BOLD);
        text(root, "小米手機請完成下面三項，否則螢幕關閉後可能收不到：\n"
                + "1. 開啟「自動啟動」\n"
                + "2. 省電策略設為「無限制」\n"
                + "3. 權限裡允許「通知類簡訊」（驗證碼簡訊需要這項）", 14);
        button(root, "① 自動啟動設定", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent();
                i.setClassName("com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity");
                openOrAppDetails(i);
            }
        });
        button(root, "② 關閉電池最佳化", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openOrAppDetails(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
            }
        });
        button(root, "③ 應用程式權限（通知類簡訊）", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent("miui.intent.action.APP_PERM_EDITOR");
                i.putExtra("extra_pkgname", getPackageName());
                openOrAppDetails(i);
            }
        });

        text(root, "\n最近紀錄", 16).setTypeface(Typeface.DEFAULT_BOLD);
        log = text(root, "", 13);
        log.setTextIsSelectable(true);

        if (checkSelfPermission(Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECEIVE_SMS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        getSharedPreferences(Config.LOG_PREFS, MODE_PRIVATE)
                .registerOnSharedPreferenceChangeListener(logListener);
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        getSharedPreferences(Config.LOG_PREFS, MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(logListener);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        refresh();
    }

    private void refresh() {
        boolean sms = checkSelfPermission(Manifest.permission.RECEIVE_SMS)
                == PackageManager.PERMISSION_GRANTED;
        boolean battery = ((PowerManager) getSystemService(Context.POWER_SERVICE))
                .isIgnoringBatteryOptimizations(getPackageName());
        Config cfg = Config.load(this);
        int queued = Outbox.size(this);
        status.setText((sms ? "✅ 已取得讀取簡訊權限" : "❌ 尚未允許接收簡訊權限（請到權限設定開啟）")
                + "\n" + (cfg.isComplete() ? "✅ 寄信設定已填寫" : "❌ 寄信設定尚未填完")
                + "\n" + (battery ? "✅ 已關閉電池最佳化" : "⚠️ 尚未關閉電池最佳化")
                + (queued > 0 ? "\n⏳ 有 " + queued + " 則簡訊等待寄出" : ""));
        String text = Config.readLog(this);
        log.setText(text.length() == 0 ? "（尚無紀錄）" : text);
    }

    private Config save() {
        Config cfg = new Config();
        cfg.enabled = enabled.isChecked();
        cfg.user = user.getText().toString().trim();
        cfg.pass = pass.getText().toString();
        cfg.to = to.getText().toString().trim();
        cfg.host = host.getText().toString().trim();
        try {
            cfg.port = Integer.parseInt(port.getText().toString().trim());
        } catch (NumberFormatException e) {
            toast("連接埠必須是數字");
            return null;
        }
        cfg.save(this);
        refresh();
        // Anything that was waiting on a fixed setting can go out now.
        if (Outbox.size(this) > 0) Outbox.scheduleRetry(this);
        return cfg;
    }

    private void sendTest() {
        final Config cfg = save();
        if (cfg == null) return;
        if (!cfg.isComplete()) {
            toast("請先把帳號、密碼、收件信箱填完");
            return;
        }
        toast("寄送中…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String result;
                try {
                    SmtpClient.send(cfg, "[簡訊轉寄] 測試信",
                            "這是測試信。收到這封信代表設定正確，之後收到的簡訊會轉寄到這個信箱。\r\n");
                    result = "測試信已寄出，請檢查信箱";
                } catch (Exception e) {
                    result = "測試信失敗: " + e.getMessage();
                }
                Config.log(getApplicationContext(), result);
                final String shown = result;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        toast(shown);
                    }
                });
            }
        }, "smtp-test").start();
    }

    private void openOrAppDetails(Intent intent) {
        try {
            startActivity(intent);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e2) {
                toast("無法開啟設定頁，請手動到系統設定調整");
            }
        }
    }

    private TextView text(LinearLayout parent, String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setLineSpacing(0, 1.2f);
        parent.addView(t);
        return t;
    }

    private EditText field(LinearLayout parent, String label, String value, int inputType) {
        TextView l = text(parent, label, 13);
        l.setPadding(0, dp(10), 0, 0);
        EditText e = new EditText(this);
        e.setInputType(inputType);
        e.setSingleLine(true);
        e.setText(value);
        parent.addView(e, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    private void button(LinearLayout parent, String label, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        parent.addView(b, lp);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
