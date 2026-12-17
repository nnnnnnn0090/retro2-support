package io.github.nnnnnnn0090.retro2;

import android.util.Log;

/** サブ画面ドライバ /dev/suboled_spi への命令。失敗しても例外は投げない。 */
final class SubOled {
    private static final String TAG = "Retro2";
    private static final String LIB = "/system/lib64/libretro2_suboled.so";
    private static boolean sLoaded;
    private static boolean sTried;

    private SubOled() {}

    private static native int nativeIoctl(int nr, byte[] data);

    private static synchronized boolean load() {
        if (!sTried) {
            sTried = true;
            try {
                System.load(LIB);
                sLoaded = true;
            } catch (Throwable t) {
                Log.e(TAG, "サブ画面ライブラリを読み込めません", t);
            }
        }
        return sLoaded;
    }

    private static void call(int nr, byte[] data, String what) {
        if (!load()) return;
        try {
            int r = nativeIoctl(nr, data);
            if (r < 0) Log.w(TAG, what + " 失敗 errno=" + (-r));
            else Log.d(TAG, what);
        } catch (Throwable t) {
            Log.e(TAG, what + " 例外", t);
        }
    }

    private static byte[] intBytes(int v) {
        return new byte[] {(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24)};
    }

    /** mode 0=消灯, 1=標準, 2=曜日つき。値は純正と同じ形式。 */
    static void mode(int mode, int missed, int message, int signal, int battery, int week) {
        byte[] b = {(byte) mode, (byte) missed, (byte) message, (byte) signal, (byte) battery, (byte) week};
        if (mode == 0) b = new byte[6];
        if (mode == 1) b[5] = 0;
        call(1, b, "mode " + mode + " miss=" + missed + " msg=" + message + " sig=" + signal + " bat=" + battery + " week=" + week);
    }

    static void calling() { call(2, intBytes(1), "calling"); }

    static void close() { call(3, intBytes(1), "close"); }

    static void backlight(boolean on) { call(5, intBytes(on ? 1 : 0), "backlight " + on); }
}
