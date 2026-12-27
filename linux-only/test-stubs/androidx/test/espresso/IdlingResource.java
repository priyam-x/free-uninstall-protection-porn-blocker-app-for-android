// Small stand-in, only so Robolectric can run without Google's test library.
package androidx.test.espresso;

public interface IdlingResource { String getName(); boolean isIdleNow(); void registerIdleTransitionCallback(ResourceCallback c); interface ResourceCallback { void onTransitionToIdle(); } }
