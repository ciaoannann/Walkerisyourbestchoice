package com.walker.smsmail;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** SMTP settings plus a small rolling activity log, both kept in app-private storage. */
final class Config {
    static final String PREFS = "config";
    static final String LOG_PREFS = "log";
    private static final int LOG_MAX_LINES = 40;

    boolean enabled;
    String host;
    int port;
    String user;
    String pass;
    String to;

    static Config load(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Config cfg = new Config();
        cfg.enabled = p.getBoolean("enabled", true);
        cfg.host = p.getString("host", "smtp.gmail.com");
        cfg.port = p.getInt("port", 465);
        cfg.user = p.getString("user", "");
        cfg.pass = p.getString("pass", "");
        cfg.to = p.getString("to", "");
        return cfg;
    }

    void save(Context c) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("enabled", enabled)
                .putString("host", host)
                .putInt("port", port)
                .putString("user", user)
                .putString("pass", pass)
                .putString("to", to)
                .apply();
    }

    boolean isComplete() {
        return host.length() > 0 && port > 0 && user.length() > 0
                && pass.length() > 0 && to.length() > 0;
    }

    /** Gmail shows app passwords in groups separated by spaces; the spaces are not part of it. */
    String effectivePassword() {
        return host.toLowerCase(Locale.ROOT).endsWith("gmail.com") ? pass.replace(" ", "") : pass;
    }

    static synchronized void log(Context c, String msg) {
        SharedPreferences p = c.getSharedPreferences(LOG_PREFS, Context.MODE_PRIVATE);
        String stamp = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(new Date());
        String text = stamp + "  " + msg + "\n" + p.getString("text", "");
        int idx = -1;
        for (int i = 0; i < LOG_MAX_LINES; i++) {
            idx = text.indexOf('\n', idx + 1);
            if (idx < 0) break;
        }
        if (idx >= 0) text = text.substring(0, idx + 1);
        p.edit().putString("text", text).commit();
    }

    static String readLog(Context c) {
        return c.getSharedPreferences(LOG_PREFS, Context.MODE_PRIVATE).getString("text", "");
    }
}
