// Small stand-in, only so Robolectric can run without Google's test library.
package androidx.test.runner.intent;

public interface IntentStubber { android.app.Instrumentation.ActivityResult getActivityResultForIntent(android.content.Intent i); }
