// Small stand-in, only so Robolectric can run without Google's test library.
package androidx.test.runner.lifecycle;

public interface ActivityLifecycleCallback { void onActivityLifecycleChanged(android.app.Activity a, Stage s); }
