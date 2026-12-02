package com.walker.smsmail;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Retries the outbox when the network is available; reschedules itself with backoff on failure. */
public class SendJobService extends JobService {
    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean done = Outbox.flush(getApplicationContext());
                jobFinished(params, !done);
            }
        }, "outbox-job").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
