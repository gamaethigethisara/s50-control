# S50 Control — ZLT S50 router Android app

ZLT S50 (Raviya Unlock firmware 1.10.1) router eka phone eken lesiyen manage karanna hadapu Kotlin / Jetpack Compose app ekak.

## Features
| Tab | Monawada karanne |
|---|---|
| **Home** | Signal (RSRP/SINR/RSRQ/RSSI, colours walin), operator, band, CA, WAN IP, data usage, connected devices, device info. Har 5 secondsakata auto refresh wenawa. |
| **Wi-Fi** | 2.4G / 5G: name, password (show/copy), ON/OFF, hide SSID. Save karanna kalin confirm karanawa. |
| **Xray** | Status (Xray, tun2socks, tun0), Start/Stop/Restart, auto-start, ping, public IP, profiles (use/delete), vmess:// / vless:// link eken aluth profile add karanna. |
| **SMS/USSD** | Inbox (read/delete), New SMS, USSD code yawala reply eka balanna. |
| **More** | Network mode (Auto/4G/3G/2G), UPnP, Reboot, Logout, okkoma router settings categories 30 (read-only view), saha full web admin panel eka (WebView). |

## Build karana widiha
1. **Android Studio** (Ladybug ho aluth ekak) install karanna.
2. Me folder eka **File → Open** eken open karanna. Gradle sync eka automatically dependencies download karanawa.
3. Phone eka USB debugging ekka connect karala **Run ▶** karanna,
   nathnam **Build → Build App Bundle(s)/APK(s) → Build APK(s)**. APK eka `app/build/outputs/apk/debug/` eke hambenawa.
4. Phone eka router Wi-Fi ekata connect karala app eka open karanna. IP `192.168.8.1`, username `user`, router password eka dala login wenna.

## Danaganna ona de
- Router API eka HTTP (encrypt karapu naha) witharai. Ehema nisa app eka `192.168.8.1`, `192.168.0.1`, `192.168.1.1` walata witharak cleartext allow karanawa (`res/xml/network_security_config.xml`).
- "Remember me" damma nam password eka Android Keystore eken encrypt karala save wenawa.
- **SMS list eka saha USSD reply eka**: router eke JS eken response field names hariyatama confirm karaganna bari una. App eka hambena field eka auto hoyanawa. Wada nokaloth `RouterApi.smsList()` / `ussd()` eke field names hadanna puluwan.
- Xray panel eke API ekata password ekak naha (`token=s50` witharai). E nisa Wi-Fi ekata connect wena ona kenekuta Xray eka control karanna puluwan.
- Me app eka WPS, firewall rules, APN edit wage complex settings **pennanawa witharai**. Ewa wenas karanna **More → Full web admin panel** eka use karanna.

## API reference (router eken hoyagaththa)
Okkoma: `POST http://192.168.8.1/cgi-bin/http.cgi`, body JSON `{cmd, method:"GET"|"POST", sessionId, ...}`.

| Wade | Request |
|---|---|
| Login token | `{cmd:232, method:"GET", sessionId:""}` → `token` |
| Login | `{cmd:100, method:"POST", username, passwd: sha256(token+password)}` → `sessionId` |
| Logout | `{cmd:101, method:"POST"}` |
| Signal / LTE | `{cmd:205}` |
| WAN / uptime / bytes | `{cmd:0}` |
| Device info | `{cmd:207}` |
| Global status | `{cmd:1003}` |
| DHCP clients | `{cmd:223}` → `dhcp_list_info[]` |
| 2.4G / 5G Wi-Fi | `{cmd:2}` / `{cmd:211}` (ssid = base64) |
| Wi-Fi save | `{cmd:2|211, method:"POST", subcmd:0, wifiOpen, broadcast, ssid:base64, key, cipherSuite, authenticationType}` |
| Network mode | GET `{cmd:218}`; POST `{cmd:218, networkMode:"6|24|3|11|10", mode5g:"0"}` |
| UPnP | `{cmd:333, method:"POST", upnpSwitch:"0|1"}` |
| Reboot | `{cmd:6, method:"POST", rebootType:1}` |
| SMS list | `{cmd:12, page_num:1, subcmd:0}` |
| SMS read | `{cmd:12, method:"POST", index}` |
| SMS delete | `{cmd:14, method:"POST", index, subcmd:0}` |
| SMS send | `{cmd:13, method:"POST", phoneNo, content:base64}` |
| USSD send | `{cmd:350, method:"POST", subcmd:"0", ussd_code}` then poll `{cmd:350}` |

Xray plugin: `GET http://192.168.8.1:90/cgi-bin/control?action=…`
`status`, `ping`, `ip`, `profile_list`, `start|stop|restart|autostart_on|autostart_off&token=s50`,
`profile_select|profile_delete&id=…&token=s50`, `apply&token=s50&name=…` (POST body = vmess/vless link).
