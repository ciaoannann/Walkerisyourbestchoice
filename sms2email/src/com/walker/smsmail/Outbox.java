package com.walker.smsmail;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Queue of received SMS waiting to be emailed. A message is written here before
 * any network attempt and removed only after the SMTP server accepts it, so a
 * message that arrives while offline goes out once the network is back.
 */
final class Outbox {
    private static final String PREFS = "outbox";
    private static final int JOB_ID = 1;
    private static final int MAX_QUEUED = 200;

    static void add(Context c, String from, String body, long time, int slot) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (p.getAll().size() >= MAX_QUEUED) {
            Config.log(c, "佇列已滿，略過來自 " + from + " 的簡訊");
            return;
        }
        try {
            JSONObject o = new JSONObject();
            o.put("from", from);
            o.put("body", body);
            o.put("time", time);
            o.put("slot", slot);
            String key = String.format(Locale.ROOT, "%015d-%015d", time, System.nanoTime() % 1000000000000000L);
            p.edit().putString(key, o.toString()).commit();
        } catch (JSONException e) {
            Config.log(c, "無法儲存簡訊: " + e);
        }
    }

    static int size(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getAll().size();
    }

    /**
     * Sends everything queued, oldest first.
     *
     * @return true when nothing is left that a later retry could deliver
     */
    static synchronized boolean flush(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<String> keys = new ArrayList<String>(p.getAll().keySet());
        if (keys.isEmpty()) return true;
        Collections.sort(keys);

        Config cfg = Config.load(c);
        if (!cfg.isComplete()) {
            Config.log(c, "尚未完成寄信設定，" + keys.size() + " 則簡訊暫存中");
            return true;
        }

        for (String key : keys) {
            String from;
            String subject;
            String text;
            try {
                JSONObject o = new JSONObject(p.getString(key, "{}"));
                from = o.getString("from");
                String body = o.getString("body");
                int slot = o.optInt("slot", -1);
                String preview = body.replaceAll("\\s+", " ").trim();
                if (preview.length() > 40) preview = preview.substring(0, 40) + "…";
                subject = "[簡訊] " + from + ": " + preview;
                text = "寄件者: " + from + "\r\n"
                        + "時間: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
                                .format(new Date(o.getLong("time"))) + "\r\n"
                        + (slot >= 0 ? "SIM 卡槽: " + (slot + 1) + "\r\n" : "")
                        + "\r\n" + body + "\r\n";
            } catch (JSONException e) {
                p.edit().remove(key).commit();
                continue;
            }
            try {
                SmtpClient.send(cfg, subject, text);
                p.edit().remove(key).commit();
                Config.log(c, "已轉寄 " + from + " 的簡訊");
            } catch (Exception e) {
                Config.log(c, "寄信失敗，稍後重試: " + e.getMessage());
                return false;
            }
        }
        return true;
    }

    /** Asks the system to run a flush as soon as there is a network connection. */
    static void scheduleRetry(Context c) {
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(c, SendJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(30000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(true)
                .build();
        ((JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE)).schedule(job);
    }
}
