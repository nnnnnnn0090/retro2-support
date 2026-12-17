package io.github.nnnnnnn0090.retro2;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.Settings;

/**
 * F1〜F4（ショートカットキー）の割り当て。キー処理と設定アプリの両方で使う。
 *
 * 設定値 Settings.Global "retro2_fkey_N"（N=1..4）:
 *   空      … 既定（純正に近いもの: 時計・カメラ・メール・ブラウザ）
 *   none    … 何もしない
 *   pkg:名前 … そのアプリ
 */
public final class Fkeys {
    public static final String KEY_PREFIX = "retro2_fkey_";

    private Fkeys() {}

    public static String get(Context c, int n) {
        try {
            return Settings.Global.getString(c.getContentResolver(), KEY_PREFIX + n);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 押したときに開く Intent。開けるものがなければ null。n は 1..4 */
    public static Intent intentFor(Context c, int n) {
        String v = get(c, n);
        PackageManager pm = c.getPackageManager();
        if (v == null || v.isEmpty()) return defaultIntent(c, n);
        if (v.equals("none")) return null;
        if (v.startsWith("pkg:")) return pm.getLaunchIntentForPackage(v.substring(4));
        return defaultIntent(c, n);
    }

    /** 既定の割り当て。候補を順に試し、端末にあるアプリで開けるものを返す。 */
    public static Intent defaultIntent(Context c, int n) {
        PackageManager pm = c.getPackageManager();
        Intent[] candidates;
        switch (n) {
            case 1:
                candidates = new Intent[] {new Intent(AlarmClock.ACTION_SHOW_ALARMS)};
                break;
            case 2:
                candidates = new Intent[] {new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)};
                break;
            case 3: // メール。なければメッセージ（SMS）
                candidates = new Intent[] {
                        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL),
                        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)};
                break;
            case 4: // ブラウザ。カテゴリを名乗っていないブラウザ（Jelly など）は https を開けるアプリで探す
                candidates = new Intent[] {
                        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER),
                        webBrowserLauncher(pm)};
                break;
            default:
                return null;
        }
        for (Intent i : candidates) {
            if (i != null && pm.resolveActivity(i, 0) != null) return i;
        }
        return null;
    }

    private static Intent webBrowserLauncher(PackageManager pm) {
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"));
        ResolveInfo ri = pm.resolveActivity(view, PackageManager.MATCH_DEFAULT_ONLY);
        String pkg = null;
        if (ri != null && ri.activityInfo != null && !"android".equals(ri.activityInfo.packageName)) {
            pkg = ri.activityInfo.packageName;
        } else {
            for (ResolveInfo r : pm.queryIntentActivities(view, 0)) {
                pkg = r.activityInfo.packageName;
                break;
            }
        }
        return pkg == null ? null : pm.getLaunchIntentForPackage(pkg);
    }

    /** 設定画面に出す、今の割り当ての名前 */
    public static String describe(Context c, int n) {
        String v = get(c, n);
        if ("none".equals(v)) return "何もしない";
        Intent i = intentFor(c, n);
        String label = label(c, i);
        if (v == null || v.isEmpty()) return "既定: " + (label == null ? "（開けるアプリがありません）" : label);
        return label == null ? "（アプリが見つかりません）" : label;
    }

    private static String label(Context c, Intent i) {
        if (i == null) return null;
        try {
            PackageManager pm = c.getPackageManager();
            ResolveInfo ri = pm.resolveActivity(i, 0);
            if (ri == null) return null;
            if (ri.activityInfo != null && "android".equals(ri.activityInfo.packageName)) {
                return "選択画面";
            }
            ComponentName cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(cn.getPackageName(), 0)));
        } catch (Throwable t) {
            return null;
        }
    }
}
