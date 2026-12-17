// コンパイル用の仮定義。実物は端末の framework にある（jar には入れない）。
package android.os;

public class SystemProperties {
    public static String get(String key) { throw new RuntimeException("stub"); }
    public static String get(String key, String def) { throw new RuntimeException("stub"); }
}
