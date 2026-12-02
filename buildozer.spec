[app]
title = JAVIS Full
package.name = javisfull
package.domain = org.javis
source.dir = .
source.include_exts = py,png,jpg,kv,atlas,json
version = 1.0
requirements = python3,kivy,requests==2.32.3,beautifulsoup4==4.12.3,soupsieve==2.6,urllib3==2.2.3,certifi,charset-normalizer==3.3.2,idna==3.10
orientation = portrait
fullscreen = 0
android.permissions = INTERNET,WAKE_LOCK
android.api = 34
android.minapi = 24
android.archs = arm64-v8a
android.accept_sdk_license = True

[buildozer]
log_level = 2
warn_on_root = 1
