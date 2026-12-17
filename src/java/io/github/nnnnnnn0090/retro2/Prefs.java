package io.github.nnnnnnn0090.retro2;

import android.content.Context;
import android.provider.Settings;

/**
 * 設定値。キー名は純正 Android 13 と同じものを使う（hall_status など）。
 * 値は Settings.Global に入れるので、adb から `settings put global ...` でも変えられる。
 */
final class Prefs {
    /** 蓋の状態 1=閉 0=開（純正と同じ。他のアプリが読めるように書いておく） */
    static final String HALL_STATUS = "hall_status";
    /** サブ画面の表示 0=消灯 1=標準 2=曜日つき（純正の既定は 1） */
    static final String DISPLAY_MODE = "display_mode";
    /** 蓋を閉じたら通話を切る（純正の既定は 1） */
    static final String HANG_UP = "hang_up_by_close_cover";
    /** 蓋を閉じたら最近のアプリを全部消す（純正の既定は 0） */
    static final String CLEAR_ALL = "clearall_by_close_cover";
    /** 1 で F1〜F4 の処理を止める（キーをそのままアプリに渡す） */
    static final String FKEY_DISABLED = "retro2_fkey_disabled";

    private Prefs() {}

    static int getInt(Context c, String key, int def) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    static String getString(Context c, String key) {
        try {
            return Settings.Global.getString(c.getContentResolver(), key);
        } catch (Throwable t) {
            return null;
        }
    }

    static void putInt(Context c, String key, int v) {
        try {
            Settings.Global.putInt(c.getContentResolver(), key, v);
        } catch (Throwable ignored) {
        }
    }
}
