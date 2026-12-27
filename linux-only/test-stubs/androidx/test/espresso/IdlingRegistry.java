// Small stand-in, only so Robolectric can run without Google's test library.
package androidx.test.espresso;

public class IdlingRegistry { static IdlingRegistry r = new IdlingRegistry(); public static IdlingRegistry getInstance() { return r; } public java.util.Collection<IdlingResource> getResources() { return new java.util.ArrayList<>(); } public java.util.Collection<android.os.Looper> getLoopers() { return new java.util.ArrayList<>(); } }
