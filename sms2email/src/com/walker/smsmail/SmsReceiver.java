package com.walker.smsmail;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public class SmsReceiver extends BroadcastReceiver {
    /** Stay under the system's broadcast deadline; the send thread keeps going after this. */
    private static final long HOLD_BROADCAST_MS = 8000;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        final Context app = context.getApplicationContext();
        if (!Config.load(app).enabled) return;

        SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (parts == null || parts.length == 0) return;

        // A long SMS arrives as several parts in one broadcast; join them per sender.
        Map<String, StringBuilder> bodies = new LinkedHashMap<String, StringBuilder>();
        long time = System.currentTimeMillis();
        for (SmsMessage part : parts) {
            if (part == null) continue;
            String from = part.getDisplayOriginatingAddress();
            if (from == null) from = "未知號碼";
            StringBuilder sb = bodies.get(from);
            if (sb == null) {
                sb = new StringBuilder();
                bodies.put(from, sb);
            }
            String body = part.getDisplayMessageBody();
            if (body != null) sb.append(body);
        }
        int slot = intent.getIntExtra("android.telephony.extra.SLOT_INDEX",
                intent.getIntExtra("slot", -1));
        for (Map.Entry<String, StringBuilder> e : bodies.entrySet()) {
            Outbox.add(app, e.getKey(), e.getValue().toString(), time, slot);
        }

        // The job is the safety net; the thread below tries right away while the
        // incoming SMS still has the device awake.
        Outbox.scheduleRetry(app);

        final PendingResult pending = goAsync();
        final AtomicBoolean finished = new AtomicBoolean(false);
        final Runnable finish = new Runnable() {
            @Override
            public void run() {
                if (finished.compareAndSet(false, true)) pending.finish();
            }
        };
        new Handler(Looper.getMainLooper()).postDelayed(finish, HOLD_BROADCAST_MS);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Outbox.flush(app);
                } finally {
                    finish.run();
                }
            }
        }, "outbox-now").start();
    }
}
