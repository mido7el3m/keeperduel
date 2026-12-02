# Run after `npx cap add android`: adds Nearby dependency and Bluetooth/Wi-Fi permissions.
import re, pathlib
root = pathlib.Path("android/app")

gradle = root / "build.gradle"
g = gradle.read_text()
dep = "implementation 'com.google.android.gms:play-services-nearby:19.0.0'"
if dep not in g:
    g = re.sub(r"dependencies\s*\{", "dependencies {\n    " + dep, g, count=1)
    gradle.write_text(g)

manifest = root / "src/main/AndroidManifest.xml"
m = manifest.read_text()
perms = [
    '<uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />',
    '<uses-permission android:name="android.permission.BLUETOOTH_ADMIN" android:maxSdkVersion="30" />',
    '<uses-permission android:name="android.permission.BLUETOOTH_ADVERTISE" />',
    '<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />',
    '<uses-permission android:name="android.permission.BLUETOOTH_SCAN" />',
    '<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />',
    '<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />',
    '<uses-permission android:name="android.permission.CHANGE_WIFI_STATE" />',
    '<uses-permission android:name="android.permission.NEARBY_WIFI_DEVICES" />',
]
missing = [p for p in perms if p not in m]
if missing:
    m = m.replace("<application", "\n    ".join(missing) + "\n\n    <application", 1)
    manifest.write_text(m)
print("android patched")
