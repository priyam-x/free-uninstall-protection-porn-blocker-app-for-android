// Small stand-in, only so Robolectric can run without Google's test library.
package androidx.test.runner.lifecycle;

public class ActivityLifecycleMonitorRegistry { static ActivityLifecycleMonitor m; public static ActivityLifecycleMonitor getInstance() { return m; } public static void registerInstance(ActivityLifecycleMonitor x) { m = x; } }
