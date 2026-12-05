package com.otectus.runic_gods.config;

/** What happens to an apostasy trial when its player disconnects. */
public enum TrialLogoutPolicy {
    /** The trial pauses, its summons are cleared, and it resumes at the phase start. */
    PAUSE,
    /** Hardcore: leaving fails the trial. Shown in the preview before it starts. */
    FAIL
}
