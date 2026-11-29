package com.mc.chatbridge;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** JobScheduler 周期任务：系统更愿意保留它，用来补心跳和拉起 HTTP。 */
public class KeepAliveJobService extends JobService {

    @Override
    public boolean onStartJob(JobParameters params) {
        try {
            KeepAlive.tick(getApplicationContext());
        } catch (Throwable ignored) {
        }
        jobFinished(params, false);
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
