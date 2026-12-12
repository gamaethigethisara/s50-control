# S50 Control

An Android app for managing the **ZLT S50 4G router** (Raviya Unlock firmware 1.10.1), built with Kotlin and Jetpack Compose.

**Developer:** Thisara Sandeepa

## Download
Every push to `main` is built by GitHub Actions. Get the latest APK from the
[Releases page](../../releases/latest), open it on your phone and allow "Install unknown apps" if asked.

## Features
| Tab | What it does |
|---|---|
| **Home** | Live signal (RSRP / SINR / RSRQ with colour-coded quality), operator, band, carrier aggregation, WAN IP, data usage, connected devices and router details. Refreshes every 5 seconds. |
| **Wi-Fi** | 2.4 GHz and 5 GHz: name, password (show / copy, strength hint), on/off and hidden network. Asks before saving. |
| **VPN** | Xray status (core, tun2socks, tun0), start / stop / restart, start on boot, latency and public IP test, server profiles, add a server from a `vmess://` or `vless://` link. |
| **Data** | Usage recorded by the router: since start, monthly traffic statistics and limit, editable traffic settings. |
| **Settings** | Mobile data, roaming, airplane mode, network mode, band lock, UPnP, DDoS, DMZ, remote port, scheduled restart, SMS and USSD, app updates, a read-only view of about 30 router sections and the full web admin panel. |

## Build from source
1. Open this folder in Android Studio (Ladybug or newer).
2. Let Gradle sync, then choose **Build → Build APK(s)**.
3. The APK is written to `app/build/outputs/apk/debug/`.

## Notes
- The router API is plain HTTP, so cleartext traffic is allowed only for local router addresses (`res/xml/network_security_config.xml`).
- "Keep me signed in" stores the password encrypted with the Android Keystore.
- SMS list and USSD reply field names were inferred from the router's web UI; the app looks for the first matching field.
- The Xray panel on port 90 has no password (only `token=s50`), so anyone on the Wi-Fi can control it.
- Complex settings (WPS, firewall rules, APN editing) are view-only in the app; use **Settings → Web admin panel** to change them.

## API reference
All calls: `POST http://192.168.8.1/cgi-bin/http.cgi` with a JSON body `{cmd, method:"GET"|"POST", sessionId, ...}`.

| Action | Request |
|---|---|
| Sign-in token | `{cmd:232, method:"GET", sessionId:""}` → `token` |
| Sign in | `{cmd:100, method:"POST", username, passwd: sha256(token+password)}` → `sessionId` |
| Sign out | `{cmd:101, method:"POST"}` |
| Signal / LTE | `{cmd:205}` |
| WAN, uptime, bytes | `{cmd:0}` |
| Device info | `{cmd:207}` |
| Global status | `{cmd:1003}` |
| DHCP clients | `{cmd:223}` → `dhcp_list_info[]` |
| 2.4 GHz / 5 GHz Wi-Fi | `{cmd:2}` / `{cmd:211}` (SSID is Base64) |
| Save Wi-Fi | `{cmd:2|211, method:"POST", subcmd:0, wifiOpen, broadcast, ssid:base64, key, cipherSuite, authenticationType}` |
| Network mode | GET `{cmd:218}`; POST `{cmd:218, networkMode:"6|24|3|11|10", mode5g:"0"}` |
| UPnP | `{cmd:333, method:"POST", upnpSwitch:"0|1"}` |
| Restart | `{cmd:6, method:"POST", rebootType:1}` |
| SMS list | `{cmd:12, page_num:1, subcmd:0}` |
| Mark SMS read | `{cmd:12, method:"POST", index}` |
| Delete SMS | `{cmd:14, method:"POST", index, subcmd:0}` |
| Send SMS | `{cmd:13, method:"POST", phoneNo, content:base64}` |
| USSD | `{cmd:350, method:"POST", subcmd:"0", ussd_code}`, then poll `{cmd:350}` |
| Mobile data / roaming / airplane | POST `{cmd:222, dialMode}` / `{cmd:220, roamingEnable}` / `{cmd:226, flightMode}` (current values in `{cmd:218}`) |
| WPS (2.4 GHz) | GET `{cmd:132, subcmd:0}`; POST `{cmd:132, subcmd:0, wlan2g_wps_switch}` |
| DDoS protection | `{cmd:275}`; POST `{cmd:275, ddosSwich}` |
| DMZ | GET `{cmd:172, subcmd:6}`; POST `{cmd:172, subcmd:6, success:true, enabled, ip}` |
| Remote access port | `{cmd:334}`; POST `{cmd:334, remotePort}` |
| Scheduled restart | `{cmd:263}`; POST `{cmd:263, timrRestartSwitch, restartHour, restartMinute, restartSecond, restartWeek:"1…7"}` |
| Traffic statistics | `{cmd:355}`; POST `{cmd:355, flow_statistics_switch, usr_total_flow, totalFlowUnit, sys_used_flow, usedFlowUnit, usr_flow_warning_percent, internet_limit_switch, …}` |
| AT command | POST `{cmd:270, atInfo: base64(command)}` → `flag` (admin only; `LIMITED_ACCESS` for the user account) |
| Band lock | GET `{cmd:161}` → `all_band_4g`, `band_4g_switch`, `band_4g_mask` (hex, bit n-1 = band n); POST `{cmd:161, band4gRadio, lock4gBand, band3gRadio, lock3gBand}` → `message:"0"` |
| Cell lock | GET `{cmd:160}`; POST `{cmd:160, subcmd:0, lte_lock_sw, lte_lock_freq, lte_lock_pci}` |

Xray plugin: `GET http://192.168.8.1:90/cgi-bin/control?action=…` —
`status`, `ping`, `ip`, `profile_list`, `start|stop|restart|autostart_on|autostart_off&token=s50`,
`profile_select|profile_delete&id=…&token=s50`, `apply&token=s50&name=…` (POST body = vmess/vless link).
