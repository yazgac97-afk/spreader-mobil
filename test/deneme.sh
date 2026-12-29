#!/bin/bash
# Sanal telefonda, örnek veriyle: ekran boyutları, küçük pencere, alarm, hata durumları
O=$PWD/cikti; P=com.eray.fxyield.deneme; mkdir -p $O /tmp/t
python3 test/sunucu.py & 
shot(){ adb exec-out screencap -p > $O/$1.png; echo "cekildi $1"; }
go(){ adb shell am start -W -n $P/com.eray.fxyield.MainActivity --es deneme 1 "$@" >/dev/null; }
size(){ adb shell wm size $1; adb shell wm density $2; sleep 3; }
logs(){ adb logcat -d > $O/logcat.txt; adb logcat -d -b crash > $O/crash.txt; }
trap logs EXIT
adb logcat -c
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell settings put system accelerometer_rotation 0
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
size 1080x2520 420
adb shell am start -W -n $P/com.eray.fxyield.MainActivity; sleep 5; shot 01_ilk_acilis
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell input keyevent BACK
adb shell am force-stop $P
go --es anahtar sk_live_test; sleep 40; shot 02_kapak
size 1080x2520 540; sleep 4; shot 03_kapak_buyuk_yazi
size 1968x2184 420; sleep 4; shot 04_acik
adb shell wm size 2184x1968; sleep 6; shot 05_acik_yatay
size 2520x1080 420; sleep 4; shot 06_kapak_yatay
size 1080x1920 480; sleep 4; shot 07_kisa_telefon
size 1080x2520 420
for i in 1 2 3; do go --ei tema $i; sleep 3; shot 08_tema$i; done
go --ei tema 0 --es panel bos; sleep 5; shot 09_bos_kademe
go --es panel alarm; sleep 3; shot 10_alarm; adb shell input keyevent BACK
# alarmı elle kur: Ocak, faiz alış, 35'e çıkınca
go --es panel alarm; sleep 2
tap(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null; B=$(adb shell cat /sdcard/u.xml | grep -o "text=\"$1\"[^>]*bounds=\"[^\"]*\"" | tail -1 | grep -o '\[[0-9]*,[0-9]*\]' | tr -d '[]' | tr '\n' ','); IFS=, read a b c d <<< "$B"; [ -n "$a" ] && adb shell input tap $(((a+c)/2)) $(((b+d)/2)) || echo "bulunamadi: $1"; sleep 1; }
tap "Faiz alış"; V=$(adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml | grep -o 'text="[0-9.]*"' | tail -1 | cut -d'"' -f2); echo "onerilen $V"
tap "$V"; sleep 2; adb shell input keycombination 113 29; adb shell input text 35; sleep 1; shot 23_alarm_klavye
tap "Alarm kur"; sleep 2; shot 24_alarm_kuruldu; adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 1
go --es panel vkg; sleep 3; shot 11_vkg; adb shell input keyevent BACK
go --es panel ayar; sleep 3; shot 12_ayar; adb shell input keyevent BACK; sleep 1
# izin yokken: Android'in kendi küçük penceresi
adb shell appops set $P SYSTEM_ALERT_WINDOW deny
adb shell input keyevent HOME; sleep 6; shot 13_izinsiz_pip
go; sleep 2
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
# izinle: çıkınca yüzen pencere
adb shell input keyevent HOME; sleep 7; shot 14_yuzen
adb shell dumpsys window windows | grep -A12 "FX Yield}" | grep -m1 "Frames\|frame=" 
adb shell input swipe 500 420 500 1500 600; sleep 1; shot 15_tasindi
adb shell am start -a android.intent.action.VIEW -d https://example.com >/dev/null; sleep 4; shot 16_baska_uygulama_ustunde
size 1968x2184 420; sleep 4; shot 17_acik_ekranda_yuzen
size 1080x2520 420
# alarm arkada çalsın
go --ef alarm 1; sleep 1; adb shell input keyevent HOME; sleep 7; shot 18_alarm_caldi
adb shell dumpsys notification --noredact | grep -c "FX Yield alarm" 
adb shell cmd statusbar expand-notifications; sleep 3; shot 19_bildirim; adb shell cmd statusbar collapse
# son uygulamalardan silinince pencere kalmalı
T=$(adb shell am stack list | tr -d '\r' | grep fxyield | grep -o "taskId=[0-9]*" | head -1 | cut -d= -f2); echo "gorev $T"
adb shell am stack remove $T; sleep 5; shot 20_silinince_yuzen
adb shell dumpsys activity services $P | grep -m2 "isForeground\|ServiceRecord"
# ekran kapalıyken alarm; ikinci tur derin uykuda, pil izni verilmiş halde
say(){ adb shell dumpsys notification --noredact | grep -c "USDTRY fiyat alış ≥ 52"; }
for tur in kapali derin; do
  go --ef alarm 52; sleep 6; adb shell input keyevent HOME; sleep 2; adb shell input keyevent SLEEP; sleep 3
  [ $tur = derin ] && { adb shell dumpsys deviceidle whitelist +$P; adb shell dumpsys battery unplug; adb shell dumpsys deviceidle force-idle; }
  A=$(say); touch /tmp/t/yukselt; sleep 45; echo "ekran $tur: once $A sonra $(say)"; rm /tmp/t/yukselt
  adb shell dumpsys deviceidle unforce >/dev/null; adb shell dumpsys battery reset; adb shell input keyevent WAKEUP; adb shell wm dismiss-keyguard; sleep 2
done
# sorgu sınırı
touch /tmp/t/sinir; sleep 45; go; sleep 5; shot 21_sinir; rm /tmp/t/sinir; sleep 65; shot 22_sinir_sonrasi
python3 - <<'P' | tee $O/sorgu.txt
import ast,collections
c=[ast.literal_eval(l) for l in open('/tmp/t/calls')]
k=collections.Counter(int(x[0]//60) for x in c);print('dakikada sorgu',sorted(k.items()))
print(collections.Counter((x[1],x[2]) for x in c))
P
logs
echo "cokme satiri: $(grep -c 'FATAL EXCEPTION' $O/crash.txt)"; grep -A12 "FATAL EXCEPTION" $O/crash.txt | head -40
grep -E " [EW] FXYield" $O/logcat.txt | head
pkill -f sunucu.py; exit 0
