#!/system/bin/sh
# Mode1 RETRO II 対応パック: 起動後に動く処理
#  1. 設定アプリに、設定値を書く権限を付ける
#  2. タッチチップ（HX83112A）を充電器ノイズ対策モードにし続ける（ゴーストタッチ対策）
#
# 2 の仕組み: チップのメモリの 0x10007F38 に 0xA55AA55A を書くと、ファームウェアは
# 「充電器がつながっている」とみなし、ノイズに強い判定に切り替わる。
# この値は、画面を消してつけ直したときやチップのリセットで消えるので、書き直し続ける。
# 書き込むのはチップのメモリだけで、ファームウェア（フラッシュ）は書き換えない。

MODDIR=${0%/*}
DBG=/proc/android_touch/debug
ADDR=10007F38
VAL=A55AA55A
BL=/sys/class/leds/lcd-backlight/brightness
LOG=$MODDIR/status.log

log() {
  # 記録は最新 50 行だけ残す
  echo "$(date '+%F %T') $1" >> "$LOG"
  tail -n 50 "$LOG" > "$LOG.tmp" && mv "$LOG.tmp" "$LOG"
}

screen_on() {
  b=$(cat "$BL" 2>/dev/null)
  [ -z "$b" ] || [ "$b" -gt 0 ]
}

is_set() {
  echo "register,r:x$ADDR" > "$DBG"
  sed -n 2p "$DBG" | grep -q '^0x5A 0xA5 0x5A 0xA5'
}

apply() {
  echo "register,w:x$ADDR:x$VAL" > "$DBG"
}

until [ "$(getprop sys.boot_completed)" = "1" ]; do sleep 2; done

pm grant io.github.nnnnnnn0090.retro2.settings android.permission.WRITE_SECURE_SETTINGS 2>/dev/null \
  || log "pm grant failed"

sleep 5
if [ ! -e "$DBG" ] || ! grep -q 'IC = HX83112A' /proc/android_touch/vendor 2>/dev/null; then
  log "HX83112A touch driver not found, noise mode off"
  exit 0
fi
log "started"

was_on=0
tick=0
while true; do
  if screen_on; then
    if [ "$was_on" = 0 ]; then
      # 画面がついた直後。ドライバがチップを初期化し終えるのを待ってから書く
      sleep 1; apply
      sleep 2; apply
      tick=0
    fi
    was_on=1
    tick=$((tick + 1))
    if [ "$tick" -ge 30 ]; then
      tick=0
      if ! is_set; then
        apply
        log "value was cleared, written again"
      fi
    fi
  else
    was_on=0
  fi
  sleep 2
done
