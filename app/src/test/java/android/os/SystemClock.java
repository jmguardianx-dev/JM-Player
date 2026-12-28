// JM: a stand-in for Android's own class, so playback logic can be tested without a phone.
package android.os;
public class SystemClock { public static long now = 0; public static long elapsedRealtime(){return now;} public static long elapsedRealtimeNanos(){return now*1000000L;} public static long uptimeMillis(){return now;} }
