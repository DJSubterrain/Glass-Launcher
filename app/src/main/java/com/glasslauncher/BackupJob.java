package com.glasslauncher;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Makes the automatic backup in the background. */
public final class BackupJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(() -> {
            boolean again = false;
            try {
                Backup.exportNow(getApplicationContext());
            } catch (Exception e) {
                LPrefs.get(getApplicationContext()).edit().putString(LPrefs.K_BACKUP_STATUS,
                        "The last automatic backup failed: " + e.getMessage()).apply();
                again = true;
            }
            jobFinished(params, again);
        }, "auto-backup").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
