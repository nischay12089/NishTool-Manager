# Builds the NishTools KernelSU/Magisk module zip.
# usage: python -I make_module_zip.py <out.zip> <framework-patch dir> <Nish-thermalizer dir>
import sys, zipfile, datetime

out, fw, nt = sys.argv[1], sys.argv[2], sys.argv[3]
VERSION, CODE = "v1.9", 10
files = {
    "system/priv-app/NishTools/NishTools.apk": fw + "/app/out/system/priv-app/NishTools/NishTools.apk",
    "system/etc/permissions/privapp-permissions-nishtools.xml": fw + "/app/privapp-permissions-nishtools.xml",
    "system/etc/sysconfig/sysconfig-nishtools.xml": fw + "/app/sysconfig-nishtools.xml",
    "thermal_daemon/android.hardware.thermal-service.qti": nt + "/target/aarch64-linux-android/release/thermal_service_qti",
    "vendor_sepolicy/thermal_clients_sepolicy.cil": nt + "/deploy/thermal_clients_sepolicy.cil",
}
texts = {
    # hides the old /system/priv-app/PifManager (com.android.pifmanager) while the module is active
    "system/priv-app/PifManager/.replace": "",
    "META-INF/com/google/android/updater-script": "#MAGISK\n",
    "META-INF/com/google/android/update-binary": """#!/sbin/sh
umask 022
ui_print() { echo "$1"; }
OUTFD=$2
ZIPFILE=$3
mount /data 2>/dev/null
[ -f /data/adb/magisk/util_functions.sh ] || { ui_print "! Magisk 20.4+ or KernelSU required"; exit 1; }
. /data/adb/magisk/util_functions.sh
install_module
exit 0
""",
    "module.prop": f"""id=nishtools
name=NishTools
version={VERSION}
versionCode={CODE}
author=nischay
description=NishTools {VERSION}: CPU/GPU monitor, battery stats, thermal profiles, game touch and USB debugging.
""",
    # magiskpolicy / ksud syntax. ColorOS runs the app (targetSdk 36) as priv_app_36.
    "sepolicy.rule": """allow priv_app_36 hal_touchfeature_xiaomi_service service_manager find
allow priv_app_36 hal_touchfeature_xiaomi_default binder { call transfer }
allow hal_touchfeature_xiaomi_default priv_app_36 binder { call transfer }
allow hal_touchfeature_xiaomi_default priv_app_36 fd use
allow priv_app hal_touchfeature_xiaomi_service service_manager find
allow priv_app hal_touchfeature_xiaomi_default binder { call transfer }
allow hal_touchfeature_xiaomi_default priv_app binder { call transfer }
allow hal_touchfeature_xiaomi_default priv_app fd use
allow mi_thermald system_userdir_file dir search
allow mi_thermald privapp_data_file dir { read watch }
allow priv_app_36 property_socket sock_file write
allow priv_app_36 init unix_stream_socket connectto
allow priv_app_36 system_prop property_service set
allow priv_app property_socket sock_file write
allow priv_app init unix_stream_socket connectto
allow priv_app system_prop property_service set
allow priv_app_36 proc_stat file { read open getattr }
allow priv_app_36 vendor_sysfs_kgsl file { read open getattr }
allow priv_app_36 vendor_sysfs_kgsl_gpuclk file { read open getattr }
allow priv_app proc_stat file { read open getattr }
allow priv_app vendor_sysfs_kgsl file { read open getattr }
allow priv_app vendor_sysfs_kgsl_gpuclk file { read open getattr }
""",
    "README.txt": f"""NishTools {VERSION}
==============

Module (KernelSU / Magisk): flash the zip and reboot.
 - Installs NishTools (com.android.nishtools) as a /system priv-app with its permission and
   power-save XMLs, and hides the old /system/priv-app/PifManager.
 - sepolicy.rule: touch HAL access, the thermal daemon's access to NishTools' scene.json, and
   Monitor tab reads of /proc/stat and the Adreno kgsl files (read-only), and
   USB debugging: privileged apps may set system_prop properties (the switch sets
   persist.sys.nischaydebug, which pif_init_props.rc acts on). That last rule applies to every
   privileged app on the phone, not only NishTools.
 - After the first boot, remove the old app's leftover copy: adb uninstall com.android.pifmanager

thermal_daemon/android.hardware.thermal-service.qti
   Nish-thermalizer daemon that reads /data/user_de/0/com.android.nishtools/files/scene.json.
   Replace /vendor/bin/hw/android.hardware.thermal-service.qti with it
   (0755 root:shell, u:object_r:mi_thermald_exec:s0). Until then, Thermal profiles, app pins and the
   charging controls are saved but ignored (the old daemon looks in the old app's folder).

vendor_sepolicy/thermal_clients_sepolicy.cil
   The daemon's and the Monitor tab's rules for a ROM without KernelSU: append to
   /vendor/etc/selinux/vendor_sepolicy.cil.

Not part of this zip: the rc spoof and locked-bootloader spoof (pif_init_props.rc / .sh) live on
/system and keep running. With stock framework.jar and services.jar, Play Integrity spoofing,
Hide Apps and device profiles are gone.
""",
}
now = datetime.datetime.now().timetuple()[:6]
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    items = [(n, t.encode()) for n, t in texts.items()] + [(n, open(p, "rb").read()) for n, p in files.items()]
    for name, data in items:
        info = zipfile.ZipInfo(name, date_time=now)
        info.compress_type = zipfile.ZIP_DEFLATED
        info.external_attr = (0o755 if name.endswith((".qti", "update-binary")) else 0o644) << 16
        z.writestr(info, data)
for i in zipfile.ZipFile(out).infolist():
    print(f"{i.file_size:>9}  {i.filename}")
