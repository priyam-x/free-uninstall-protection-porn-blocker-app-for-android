// Small stand-in, only so Robolectric can run without Google's test library.
package androidx.test.internal.runner.lifecycle;
import androidx.test.runner.lifecycle.*;
public class ApplicationLifecycleMonitorImpl implements ApplicationLifecycleMonitor { public void signalLifecycleChange(android.app.Application a, ApplicationStage s) {} }
