#!/system/bin/sh
# Runs on the emulator as root, with the system partitions remounted read-write.
# $1 = the name shown as the phone's model.
NAME="$1"
[ -n "$NAME" ] || exit 1

for f in /system/build.prop /system_ext/etc/build.prop /product/etc/build.prop \
         /vendor/build.prop /odm/etc/build.prop /system_dlkm/etc/build.prop /vendor_dlkm/etc/build.prop; do
    [ -f "$f" ] || continue
    [ -f "$f.azhal-orig" ] || cp -p "$f" "$f.azhal-orig"      # keep the original beside it
    sed -i \
        -e "s/^\(ro\.product\.[a-z_.]*model\)=.*/\1=$NAME/" \
        -e "s/^\(ro\.product\.[a-z_.]*brand\)=.*/\1=Azhal/" \
        -e "s/^\(ro\.product\.[a-z_.]*manufacturer\)=.*/\1=Azhal/" \
        -e "s/^ro\.build\.display\.id=.*/ro.build.display.id=OS azhal 1.0/" \
        "$f"
done

# Build label shown in Settings > About phone
f=/system/build.prop
if grep -q '^ro.build.display.id=' "$f"; then
    sed -i "s/^ro\.build\.display\.id=.*/ro.build.display.id=OS azhal 1.0/" "$f"
else
    echo "ro.build.display.id=OS azhal 1.0" >> "$f"
fi

# The image also ships a dark-theme animation, which wins when the phone is in dark mode.
for extra in /product/media/bootanimation-dark.zip; do
    [ -f "$extra" ] || continue
    [ -f "$extra.azhal-orig" ] || cp -p "$extra" "$extra.azhal-orig"
    cp /product/media/bootanimation.zip "$extra"
done
chmod 644 /product/media/bootanimation*.zip
chown root:root /product/media/bootanimation*.zip
restorecon -R /product/media 2>/dev/null
sync
grep -q "model=$NAME" /product/etc/build.prop /system/build.prop /vendor/build.prop 2>/dev/null && echo branded
