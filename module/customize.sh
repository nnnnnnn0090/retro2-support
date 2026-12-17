# Mode1 RETRO II（MD06P）だけに入れる
dev="$(getprop ro.product.vendor.device)"
[ -z "$dev" ] && dev="$(getprop ro.product.device)"
if [ "$dev" != "MD06P" ]; then
  abort "! Mode1 RETRO II（MD06P）ではありません（$dev）。"
fi
if ! grep -qx 'mtk-kpd' /sys/class/input/input*/name 2>/dev/null; then
  abort "! テンキー（mtk-kpd）が見つかりません。"
fi
# LineageOS 系の DeviceKeyHandler の仕組みが必要
if [ ! -f /system/framework/org.lineageos.platform-res.apk ]; then
  abort "! LineageOS 系の GSI（crDroid など）ではありません。"
fi
if [ ! -f /system_ext/priv-app/LineageParts/LineageParts.apk ]; then
  ui_print "! LineageParts が見つかりません。キー処理が読み込まれない可能性があります。"
fi
[ -e /dev/suboled_spi ] || ui_print "! /dev/suboled_spi がありません。サブ画面は動きません。"

# このパックに含めた機能の、以前の単体モジュールは外す（次の再起動で消える）
for old in hx83112a_noise_mode retro2_flip_lid; do
  if [ -d "/data/adb/modules/$old" ]; then
    touch "/data/adb/modules/$old/remove"
    ui_print "- 単体モジュール $old はこのパックに含まれるので、削除します"
  fi
done

set_perm "$MODPATH/service.sh" 0 0 0755
set_perm "$MODPATH/system/bin/suboled" 0 2000 0755
ui_print "- 再起動すると有効になります"
