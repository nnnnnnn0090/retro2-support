package io.github.nnnnnnn0090.retro2.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.preference.SwitchPreference;
import android.provider.Settings;
import android.widget.Toast;

import io.github.nnnnnnn0090.retro2.Fkeys;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * RETRO II の設定。値は Settings.Global に書く（キー処理は system_server 側でそれを読む）。
 * キー名は純正 Android 13 と同じ（display_mode など）。
 */
public class SettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState == null) {
            SettingsFragment f = new SettingsFragment();
            Bundle args = new Bundle();
            args.putInt("key", getIntent().getIntExtra("key", 0));
            f.setArguments(args);
            getFragmentManager().beginTransaction().replace(android.R.id.content, f).commit();
        }
    }

    public static class SettingsFragment extends PreferenceFragment {
        private ContentResolver mCr;
        private final Preference[] mFkeyPrefs = new Preference[5];

        @Override
        public void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            Context c = getActivity();
            mCr = c.getContentResolver();
            PreferenceScreen screen = getPreferenceManager().createPreferenceScreen(c);
            setPreferenceScreen(screen);

            // サブディスプレイ
            PreferenceCategory sub = category(screen, "サブディスプレイ");
            ListPreference mode = new ListPreference(c);
            mode.setPersistent(false);
            mode.setKey("display_mode");
            mode.setTitle("蓋を閉じたときの表示");
            mode.setDialogTitle("蓋を閉じたときの表示");
            mode.setEntries(new CharSequence[] {"表示しない", "標準", "曜日つき"});
            mode.setEntryValues(new CharSequence[] {"0", "1", "2"});
            mode.setValue(String.valueOf(getInt("display_mode", 1)));
            mode.setSummary(mode.getEntry());
            mode.setOnPreferenceChangeListener((p, v) -> {
                if (!putInt("display_mode", Integer.parseInt((String) v))) return false;
                ListPreference lp = (ListPreference) p;
                lp.setValue((String) v);
                lp.setSummary(lp.getEntry());
                return false;
            });
            sub.addPreference(mode);

            // 蓋
            PreferenceCategory lid = category(screen, "蓋を閉じたとき");
            lid.addPreference(globalSwitch(c, "hang_up_by_close_cover", 1,
                    "通話を切る", "通話中に蓋を閉じると通話を終了します"));
            lid.addPreference(globalSwitch(c, "clearall_by_close_cover", 0,
                    "最近使ったアプリを消去", "蓋を閉じると、最近使ったアプリの一覧を空にします"));

            // ショートカットキー
            PreferenceCategory keys = category(screen, "ショートカットキー（F1〜F4）");
            SwitchPreference enable = new SwitchPreference(c);
            enable.setPersistent(false);
            enable.setTitle("ショートカットキーを使う");
            enable.setSummary("オフにすると、キーをそのままアプリに渡します");
            enable.setChecked(getInt("retro2_fkey_disabled", 0) == 0);
            enable.setOnPreferenceChangeListener((p, v) -> putInt("retro2_fkey_disabled", (Boolean) v ? 0 : 1));
            keys.addPreference(enable);
            for (int n = 1; n <= 4; n++) {
                final int key = n;
                Preference p = new Preference(c);
                p.setTitle("F" + n);
                p.setOnPreferenceClickListener(x -> {
                    pickApp(key);
                    return true;
                });
                mFkeyPrefs[n] = p;
                keys.addPreference(p);
            }
            Preference hint = new Preference(c);
            hint.setSelectable(false);
            hint.setSummary("キーを長押しすると、この画面が開きます");
            keys.addPreference(hint);
            refreshFkeys();

            int k = getArguments() == null ? 0 : getArguments().getInt("key", 0);
            if (k >= 1 && k <= 4) pickApp(k);
        }

        private PreferenceCategory category(PreferenceScreen s, String title) {
            PreferenceCategory pc = new PreferenceCategory(getActivity());
            pc.setTitle(title);
            s.addPreference(pc);
            return pc;
        }

        private SwitchPreference globalSwitch(Context c, String key, int def, String title, String summary) {
            SwitchPreference sp = new SwitchPreference(c);
            sp.setPersistent(false);
            sp.setTitle(title);
            sp.setSummary(summary);
            sp.setChecked(getInt(key, def) == 1);
            sp.setOnPreferenceChangeListener((p, v) -> putInt(key, (Boolean) v ? 1 : 0));
            return sp;
        }

        private void refreshFkeys() {
            for (int n = 1; n <= 4; n++) {
                if (mFkeyPrefs[n] != null) mFkeyPrefs[n].setSummary(Fkeys.describe(getActivity(), n));
            }
        }

        /** アプリの一覧から選ぶ */
        private void pickApp(int n) {
            Context c = getActivity();
            PackageManager pm = c.getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
            List<String[]> items = new ArrayList<>(); // {表示名, パッケージ}
            List<String> seen = new ArrayList<>();
            for (ResolveInfo ri : apps) {
                String pkg = ri.activityInfo.packageName;
                if (seen.contains(pkg) || pkg.equals(c.getPackageName())) continue;
                seen.add(pkg);
                items.add(new String[] {String.valueOf(ri.loadLabel(pm)), pkg});
            }
            Collections.sort(items, (a, b) -> a[0].compareToIgnoreCase(b[0]));

            final List<String> values = new ArrayList<>();
            List<CharSequence> labels = new ArrayList<>();
            labels.add("既定に戻す");
            values.add("");
            labels.add("何もしない");
            values.add("none");
            for (String[] it : items) {
                labels.add(it[0]);
                values.add("pkg:" + it[1]);
            }
            new AlertDialog.Builder(c)
                    .setTitle("F" + n + " で開くアプリ")
                    .setItems(labels.toArray(new CharSequence[0]), (d, which) -> {
                        String v = values.get(which);
                        try {
                            Settings.Global.putString(mCr, Fkeys.KEY_PREFIX + n, v.isEmpty() ? null : v);
                        } catch (SecurityException e) {
                            noPermission();
                        }
                        refreshFkeys();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        }

        private int getInt(String key, int def) {
            return Settings.Global.getInt(mCr, key, def);
        }

        private boolean putInt(String key, int v) {
            try {
                return Settings.Global.putInt(mCr, key, v);
            } catch (SecurityException e) {
                noPermission();
                return false;
            }
        }

        private void noPermission() {
            Toast.makeText(getActivity(), "設定を書き込む権限がありません。再起動してから開き直してください。",
                    Toast.LENGTH_LONG).show();
        }
    }
}
