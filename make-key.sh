#!/bin/sh
keytool -genkeypair -keystore release.jks -alias cctv -keyalg RSA -keysize 2048 -validity 36500 -storepass "$1" -keypass "$1" -dname "CN=nimit"
echo "--- KEYSTORE_B64 ---"; base64 -w0 release.jks; echo
echo "สำรอง release.jks ไว้ให้ดี"
