#!/sbin/sh
# ADDOND_VERSION=3
# Keeps Bramble through LineageOS updates.
. /tmp/backuptool.functions
files() { cat <<EOF
product/etc/permissions/privapp-ca.itsraiden.bramble.xml
product/etc/sysconfig/ca.itsraiden.bramble.xml
product/priv-app/Bramble/Bramble.apk
product/overlay/BrambleSwitcher.apk
EOF
}
case "$1" in
  backup) files | while read -r f; do backup_file "$S/$f"; done ;;
  restore) files | while read -r f; do restore_file "$S/$f"; done ;;
esac
