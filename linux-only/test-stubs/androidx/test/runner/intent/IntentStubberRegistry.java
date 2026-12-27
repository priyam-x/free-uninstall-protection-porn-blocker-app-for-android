// Small stand-in, only so Robolectric can run without Google's test library.
package androidx.test.runner.intent;

public class IntentStubberRegistry { public static boolean isLoaded() { return false; } public static IntentStubber getInstance() { return null; } }
