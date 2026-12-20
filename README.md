> [!WARNING]
> **This fork was extensively modified with AI assistance. Use it at your own risk.**
> DPI Tunnel runs with root privileges and can change Android’s proxy settings and firewall rules. Bugs or misconfiguration can disrupt connectivity or route traffic in unexpected ways. Review the code and try it on a spare device or a network where you can tolerate an outage before relying on it. This software is provided **as is, without warranty**. See the [GNU GPL v3 license](LICENSE).

# DPI Tunnel for Android

DPI Tunnel is a local proxy for rooted Android devices. It uses techniques that interfere with deep packet inspection (DPI) to help reach blocked or throttled sites on some networks. Traffic leaves through your existing internet connection, so your public IP address stays the same. There’s no VPN server or account to set up.

This fork uses Jetpack Compose and Material 3 Expressive for the Android UI and bundles [DPITunnel-cli](https://github.com/salihefee/DPITunnel-cli) as its native daemon.

## Screenshots

<p align="center">
  <img src="assets/home.webp" alt="Home showing the running tunnel, active profile, and proxy status" width="30%">
  <img src="assets/profiles.webp" alt="Profiles showing a default profile and network-specific profiles" width="30%">
  <img src="assets/settings.webp" alt="Settings showing startup, proxy mode, and app selection controls" width="30%">
</p>

## Installing

You need **Android 7.0 (API 24) or later** and working root access, for example from Magisk, KernelSU or APatch.

1. Download `DPITunnel-v2.0.apk` from the [latest release](https://github.com/salihefee/DPITunnel-android/releases/latest).
2. If you have DPI Tunnel from the [original project](https://github.com/nomoresat/DPITunnel-android) or a build of your own, uninstall it first. This release is signed with a different key, so Android won’t install it as an update. Uninstalling removes your profiles, so note any settings you want to keep.
3. Open the APK on your device and allow installing from that source if Android asks.
4. Open DPI Tunnel and allow root access. If your root manager doesn’t ask, turn on root for DPI Tunnel in its list of apps, then select **Try again**.

To check the download, compare its SHA-256 checksum with the one in the release notes:

```sh
sha256sum DPITunnel-v2.0.apk
```

## Getting started

1. In **Profiles**, create a profile and make it the default, or assign it to the network where it should apply.
2. In **Settings**, choose **HTTP proxy** or **Transparent**. For transparent mode, select the apps whose traffic you want to redirect.
3. Open **Home** and start the tunnel. **Active profile** shows which profile the daemon is using. If you change settings while the tunnel is running, restart it to apply them.

If a site still won’t open, edit the profile and select **Find settings**. Enter a site that’s blocked on your current network. If the wizard finds working settings, save the profile to keep them. Results depend on how the network filters traffic.

## What you can configure

- **Profiles by network.** The daemon can switch profiles when the active network changes and use the default profile when there’s no match.
- **Proxy mode.** HTTP mode can set Android’s proxy for apps that honor it. Transparent mode redirects web traffic from the apps you select. Turn off **Apply to the device** to run the local proxy without applying it to Android traffic.
- **DNS.** Configure DNS-over-HTTPS in a profile or use **Custom IPs** to set a fixed address for a hostname.
- **Startup.** Start the tunnel on boot or toggle it from Android Quick Settings.

## Building from source

Set up JDK 21, Android SDK platform 37.2, and the Android SDK’s NDK and CMake packages. The native build also uses Perl and Make to build OpenSSL.

```sh
git clone --recurse-submodules https://github.com/salihefee/DPITunnel-android.git
cd DPITunnel-android
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. If you already cloned the repository without its submodules, run `git submodule update --init --recursive` before building.

To build a signed release with `./gradlew :app:assembleRelease`, add your keystore’s details to `~/.gradle/gradle.properties` as `dpitunnel.storeFile`, `dpitunnel.storePassword`, `dpitunnel.keyAlias` and `dpitunnel.keyPassword`. Without them, the release APK is unsigned.

## Credits and license

This is a fork of [nomoresat’s DPI Tunnel for Android](https://github.com/nomoresat/DPITunnel-android). It uses [libsu](https://github.com/topjohnwu/libsu) for root access. See [LICENSE](LICENSE) for the license terms and warranty disclaimer.
