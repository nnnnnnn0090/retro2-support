// コンパイル用の仮定義。実物は端末の framework にある（jar には入れない）。
package com.android.internal.os;

import android.view.KeyEvent;

public interface DeviceKeyHandler {
    KeyEvent handleKeyEvent(KeyEvent event);
}
