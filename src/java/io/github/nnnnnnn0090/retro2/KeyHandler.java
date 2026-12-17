package io.github.nnnnnnn0090.retro2;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemProperties;
import android.os.UserHandle;
import android.provider.CallLog;
import android.telecom.TelecomManager;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;
import android.util.Log;
import android.view.KeyEvent;

import com.android.internal.os.DeviceKeyHandler;

import java.lang.reflect.Method;
import java.util.Calendar;

/**
 * Mode1 RETRO II の端末専用キー処理。
 *
 * crDroid（LineageOS 系）の DeviceKeyHandler として system_server に読み込まれ、
 * PhoneWindowManager がキーを処理する前に呼ばれる。
 * ここで例外を外に出すと system_server が落ちるので、すべて Throwable で受け止める。
 */
public final class KeyHandler implements DeviceKeyHandler {
    static final String TAG = "Retro2";

    // mtk-kpd のスキャンコード（蓋）。keylayout で SLEEP / WAKEUP に割り当ててある。
    private static final int SCAN_LID_CLOSE = 87; // KEY_F11
    private static final int SCAN_LID_OPEN = 88;  // KEY_F12

    private static final long LONG_PRESS_MS = 700;
    private static final long REFRESH_MS = 60_000;

    private final Context mContext;
    private Handler mHandler;
    private volatile boolean mReady;
    private volatile boolean mLidClosed;

    // F1〜F4 の押下状態（KEYCODE_F1..F4 の添字 0..3）
    private final boolean[] mFkeyConsumed = new boolean[4];
    private final boolean[] mFkeyLongDone = new boolean[4];
    private final Runnable[] mFkeyLong = new Runnable[4];

    public KeyHandler(Context context) {
        mContext = context;
        try {
            HandlerThread t = new HandlerThread("retro2");
            t.start();
            mHandler = new Handler(t.getLooper());
            for (int i = 0; i < 4; i++) {
                final int n = i;
                mFkeyLong[i] = () -> onFkeyLong(n);
            }
            mHandler.postDelayed(this::waitBoot, 3000);
            Log.i(TAG, "KeyHandler を読み込みました");
        } catch (Throwable t) {
            Log.e(TAG, "初期化に失敗", t);
        }
    }

    // ---------------------------------------------------------------- キー

    @Override
    public KeyEvent handleKeyEvent(KeyEvent event) {
        try {
            return handle(event);
        } catch (Throwable t) {
            Log.e(TAG, "handleKeyEvent で例外", t);
            return event;
        }
    }

    private KeyEvent handle(KeyEvent ev) {
        if (mHandler == null) return ev;
        final int code = ev.getKeyCode();
        final int scan = ev.getScanCode();
        final int action = ev.getAction();

        if (Prefs.getInt(mContext, "retro2_debug", 0) == 1) {
            Log.d(TAG, "key code=" + code + " scan=" + scan + " action=" + action
                    + " repeat=" + ev.getRepeatCount() + " dev=" + ev.getDeviceId());
        }

        // 蓋。キーそのものは通常どおり SLEEP / WAKEUP として処理させる（画面のオン・オフ）。
        if (code == KeyEvent.KEYCODE_SLEEP && scan == SCAN_LID_CLOSE) {
            if (action == KeyEvent.ACTION_DOWN) mHandler.post(this::onLidClosed);
            return ev;
        }
        if (code == KeyEvent.KEYCODE_WAKEUP && scan == SCAN_LID_OPEN) {
            if (action == KeyEvent.ACTION_DOWN) mHandler.post(this::onLidOpened);
            return ev;
        }

        // F1〜F4（ショートカットキー）
        if (code >= KeyEvent.KEYCODE_F1 && code <= KeyEvent.KEYCODE_F4) {
            return handleFkey(ev, code - KeyEvent.KEYCODE_F1);
        }
        return ev;
    }

    private KeyEvent handleFkey(KeyEvent ev, int n) {
        if (ev.getAction() == KeyEvent.ACTION_DOWN) {
            if (ev.getRepeatCount() != 0) return mFkeyConsumed[n] ? null : ev;
            if (!mReady || Prefs.getInt(mContext, Prefs.FKEY_DISABLED, 0) == 1 || !isInteractive()
                    || (n == 2 || n == 3) && isImeShowing()) {
                // III（あ/A/1）・IV（記号）は、文字入力中はキーボードに渡す（純正と同じ）
                mFkeyConsumed[n] = false;
                return ev;
            }
            mFkeyConsumed[n] = true;
            mFkeyLongDone[n] = false;
            mHandler.removeCallbacks(mFkeyLong[n]);
            mHandler.postDelayed(mFkeyLong[n], LONG_PRESS_MS);
            return null;
        }
        if (ev.getAction() == KeyEvent.ACTION_UP) {
            if (!mFkeyConsumed[n]) return ev;
            mFkeyConsumed[n] = false;
            mHandler.removeCallbacks(mFkeyLong[n]);
            if (!mFkeyLongDone[n] && !ev.isCanceled()) {
                mHandler.post(() -> onFkeyShort(n));
            }
            return null;
        }
        return ev;
    }

    private void onFkeyShort(int n) {
        try {
            Intent i = Fkeys.intentFor(mContext, n + 1);
            if (i == null) {
                Log.i(TAG, "F" + (n + 1) + ": 開くアプリがありません");
                return;
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
            Log.i(TAG, "F" + (n + 1) + " → " + i);
        } catch (Throwable t) {
            Log.w(TAG, "F" + (n + 1) + " のアプリを開けません", t);
        }
    }

    private void onFkeyLong(int n) {
        mFkeyLongDone[n] = true;
        // 長押し: 割り当てを変える画面（設定アプリができたらそこを開く）
        try {
            Intent i = new Intent("io.github.nnnnnnn0090.retro2.action.FKEY_SETTINGS");
            i.putExtra("key", n + 1);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.resolveActivity(mContext.getPackageManager()) != null) startActivity(i);
            Log.i(TAG, "F" + (n + 1) + " 長押し");
        } catch (Throwable t) {
            Log.w(TAG, "F" + (n + 1) + " 長押しの処理に失敗", t);
        }
    }

    // ---------------------------------------------------------------- 蓋

    private void onLidClosed() {
        if (mLidClosed) return;
        mLidClosed = true;
        Log.i(TAG, "蓋: 閉");
        Prefs.putInt(mContext, Prefs.HALL_STATUS, 1);
        SubOled.backlight(false);
        if (!mReady) return;

        TelecomManager tm = mContext.getSystemService(TelecomManager.class);
        if (Prefs.getInt(mContext, Prefs.HANG_UP, 1) == 1 && tm != null) {
            try {
                if (tm.isInCall()) {
                    boolean ok = tm.endCall();
                    Log.i(TAG, "蓋を閉じたので通話を切りました: " + ok);
                }
            } catch (Throwable t) {
                Log.w(TAG, "通話を切れません", t);
            }
        }
        if (Prefs.getInt(mContext, Prefs.CLEAR_ALL, 0) == 1) {
            removeAllRecentTasks();
        }
        updateSubDisplay();
        mHandler.removeCallbacks(mRefresh);
        mHandler.postDelayed(mRefresh, REFRESH_MS);
    }

    private void onLidOpened() {
        mLidClosed = false;
        Log.i(TAG, "蓋: 開");
        mHandler.removeCallbacks(mRefresh);
        Prefs.putInt(mContext, Prefs.HALL_STATUS, 0);
        SubOled.close();
        mHandler.postDelayed(() -> SubOled.backlight(true), 200);
        if (!mReady) return;
        try {
            TelephonyManager ph = mContext.getSystemService(TelephonyManager.class);
            TelecomManager tm = mContext.getSystemService(TelecomManager.class);
            if (ph != null && tm != null && ph.getCallState() == TelephonyManager.CALL_STATE_RINGING) {
                tm.showInCallScreen(false);
                Log.i(TAG, "着信中なので通話画面を出しました");
            }
        } catch (Throwable t) {
            Log.w(TAG, "通話画面を出せません", t);
        }
    }

    private final Runnable mRefresh = new Runnable() {
        @Override public void run() {
            if (!mLidClosed) return;
            updateSubDisplay();
            mHandler.postDelayed(this, REFRESH_MS);
        }
    };

    // ---------------------------------------------------------------- サブ画面

    /** 純正 PhoneWindowManager.hall() と同じ判断で、サブ画面に表示内容を送る。 */
    private void updateSubDisplay() {
        if (!mLidClosed) return;
        try {
            if (isInCallOrRinging()) {
                SubOled.calling();
                return;
            }
            int mode = Prefs.getInt(mContext, Prefs.DISPLAY_MODE, 1);
            int missed = readMissedCall();
            int message = readUnreadMessage();
            int signal = readSignal();
            int battery = readBattery();
            if (mode == 2) {
                SubOled.mode(2, missed, message, signal, battery, readWeek());
            } else if (mode == 1) {
                SubOled.mode(1, missed, message, signal, battery, 0);
            } else {
                SubOled.mode(0, 0, 0, 0, 0, 0);
            }
        } catch (Throwable t) {
            Log.w(TAG, "サブ画面の更新に失敗", t);
        }
    }

    private boolean isInCallOrRinging() {
        try {
            TelephonyManager tm = mContext.getSystemService(TelephonyManager.class);
            return tm != null && tm.getCallState() != TelephonyManager.CALL_STATE_IDLE;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 不在着信があれば 1 */
    private int readMissedCall() {
        return count(CallLog.Calls.CONTENT_URI,
                CallLog.Calls.TYPE + "=" + CallLog.Calls.MISSED_TYPE + " AND " + CallLog.Calls.NEW + "=1") > 0 ? 1 : 0;
    }

    /** 未読の SMS・MMS があれば 1 */
    private int readUnreadMessage() {
        int n = count(Uri.parse("content://sms/inbox"), "read=0");
        if (n <= 0) n = count(Uri.parse("content://mms/inbox"), "read=0");
        return n > 0 ? 1 : 0;
    }

    private int count(Uri uri, String selection) {
        try (Cursor c = mContext.getContentResolver().query(uri, new String[] {"_id"}, selection, null, null)) {
            return c == null ? 0 : c.getCount();
        } catch (Throwable t) {
            return 0;
        }
    }

    /** SIM がなければ 0、あれば電波レベル+1（1〜5） */
    private int readSignal() {
        try {
            TelephonyManager tm = mContext.getSystemService(TelephonyManager.class);
            if (tm == null || tm.getSimState() != TelephonyManager.SIM_STATE_READY) return 0;
            SignalStrength s = tm.getSignalStrength();
            return s == null ? 0 : s.getLevel() + 1;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 電池 0〜4（残量 ÷ 20、上限 4） */
    private int readBattery() {
        try {
            BatteryManager bm = mContext.getSystemService(BatteryManager.class);
            int p = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            return Math.max(0, Math.min(4, p / 20));
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 月曜 0 〜 日曜 6 */
    private static int readWeek() {
        int dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK); // 日曜 1 〜 土曜 7
        return (dow + 5) % 7;
    }

    // ---------------------------------------------------------------- 起動後の準備

    private void waitBoot() {
        try {
            if (!"1".equals(SystemProperties.get("sys.boot_completed"))) {
                mHandler.postDelayed(this::waitBoot, 2000);
                return;
            }
            registerWatchers();
            mReady = true;
            Log.i(TAG, "準備完了");
        } catch (Throwable t) {
            Log.e(TAG, "起動後の準備に失敗", t);
        }
    }

    private void registerWatchers() {
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_DATE_CHANGED);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
        BroadcastReceiver r = new BroadcastReceiver() {
            private int mLastBattery = -1;
            @Override public void onReceive(Context c, Intent i) {
                if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
                    int b = readBattery();
                    if (b == mLastBattery) return;
                    mLastBattery = b;
                }
                updateSubDisplay();
            }
        };
        mContext.registerReceiver(r, f, null, mHandler, Context.RECEIVER_EXPORTED);

        ContentObserver o = new ContentObserver(mHandler) {
            @Override public void onChange(boolean selfChange) { updateSubDisplay(); }
        };
        try {
            mContext.getContentResolver().registerContentObserver(CallLog.Calls.CONTENT_URI, true, o);
            mContext.getContentResolver().registerContentObserver(Uri.parse("content://mms-sms/"), true, o);
            mContext.getContentResolver().registerContentObserver(Uri.parse("content://sms/"), true, o);
        } catch (Throwable t) {
            Log.w(TAG, "通話履歴・SMS の監視を登録できません", t);
        }
    }

    // ---------------------------------------------------------------- 小道具

    private boolean isInteractive() {
        try {
            PowerManager pm = mContext.getSystemService(PowerManager.class);
            return pm != null && pm.isInteractive();
        } catch (Throwable t) {
            return false;
        }
    }

    private Object mWmInternal;
    private Method mImeHeight;

    /** 画面にキーボード（入力方法のウィンドウ）が出ているか。 */
    private boolean isImeShowing() {
        try {
            if (mImeHeight == null) {
                ClassLoader cl = KeyHandler.class.getClassLoader();
                Class<?> wmi = Class.forName("com.android.server.wm.WindowManagerInternal", false, cl);
                Class<?> ls = Class.forName("com.android.server.LocalServices", false, cl);
                mWmInternal = ls.getMethod("getService", Class.class).invoke(null, wmi);
                mImeHeight = wmi.getMethod("getInputMethodWindowVisibleHeight", int.class);
            }
            return (int) mImeHeight.invoke(mWmInternal, android.view.Display.DEFAULT_DISPLAY) > 0;
        } catch (Throwable t) {
            Log.w(TAG, "キーボードの表示状態を調べられません", t);
            return false;
        }
    }

    private void startActivity(Intent i) throws Exception {
        Method m = Context.class.getMethod("startActivityAsUser", Intent.class, UserHandle.class);
        UserHandle current = (UserHandle) UserHandle.class.getField("CURRENT").get(null);
        m.invoke(mContext, i, current);
    }

    private void removeAllRecentTasks() {
        try {
            Class<?> atm = Class.forName("android.app.ActivityTaskManager");
            Object svc = atm.getMethod("getService").invoke(null);
            svc.getClass().getMethod("removeAllVisibleRecentTasks").invoke(svc);
            Log.i(TAG, "最近のアプリを全部消しました");
        } catch (Throwable t) {
            Log.w(TAG, "最近のアプリを消せません", t);
        }
    }
}
