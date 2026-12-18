# <img src="./docs/screenshots/icon.png" width="36" alt=""> BT Restore: Android Bluetooth call audio fix

BT Restore is an Android app that helps get call audio back into a Bluetooth
headset without rebooting the phone. It's a **workaround**, not a firmware fix.

> [!WARNING]
> **Don't install a random APK from GitHub. That includes mine.**
> BT Restore needs `WRITE_SECURE_SETTINGS`, which lets an app change system
> settings well beyond Bluetooth scanning. [Try the manual steps first](#manual-recovery-without-rebooting).
> If you want one-tap recovery, [review the code and build it yourself](#build-from-source-recommended).

## Screenshots

<table>
  <tr>
    <th>BT Restore</th>
    <th>Home screen and notifications</th>
  </tr>
  <tr>
    <td align="center" valign="middle">
      <img src="./docs/screenshots/app.png" width="340" alt="BT Restore with Buds4 Pro linked, monitoring on, and buttons to reconnect, add a shortcut or restore Bluetooth">
    </td>
    <td align="center" valign="middle">
      <p><img src="./docs/screenshots/shortcut.png" width="100" alt="Fix BT calls home-screen shortcut"></p>
      <p><img src="./docs/screenshots/status.png" width="23" alt="BT Restore status bar icon"> Monitoring is on</p>
      <p><img src="./docs/screenshots/collapsed.png" width="440" alt="Compact notification: Watching Bluetooth call audio, alert only"></p>
      <img src="./docs/screenshots/expanded.png" width="440" alt="Expanded notification with the Restore action and a warning that all Bluetooth devices will disconnect">
    </td>
  </tr>
</table>

On this Galaxy S23 Ultra, tap **Fix BT calls** or expand the notification
and tap **Restore**. Both start recovery immediately. **End private calls
first**: Bluetooth disconnects briefly and audio may switch to the speaker.

## Why this project exists

I'd answer a WhatsApp or Microsoft Teams call with my headset connected,
only to hear the other person through the phone. Sometimes Teams still
showed the Bluetooth icon while Android was using the earpiece. Rebooting
helped, but the problem kept coming back.

I had the same problem with **LG TONE Free FP8** earbuds and **Samsung Galaxy
Buds4 Pro** on the same Galaxy S23 Ultra. Switching headset brands didn't
solve it, so I checked what the phone was actually doing during a call.

Android requested a Bluetooth voice connection, but the controller repeatedly
returned `0x0A` (Synchronous Connection Limit to a Device Exceeded). An
ordinary Bluetooth toggle didn't clear it. Temporarily turning off Bluetooth
scanning before cycling Bluetooth let the controller restart. The next voice
connection worked. BT Restore automates that sequence.

## Setup where the problem occurred

| Component | Configuration and evidence |
| --- | --- |
| Phone | Samsung Galaxy S23 Ultra (S23U, SM-S918B) |
| Software during testing | Android 17, One UI 9, firmware `S918BXXSAGZK4`, November 2026 security patch |
| Calls | WhatsApp in the personal profile and Microsoft Teams in an Android work profile |
| Samsung Galaxy Buds4 Pro | Verified Teams voice-link recovery, automatic reconnection and two-way audio on a WhatsApp call |
| LG TONE Free FP8 (LG TONE FP8) | Same symptoms on this phone before the investigation. No controller trace or recovery test with the FP8 |
| Other accessories | Samsung Galaxy Watch5 connected for calls; multiple Galaxy SmartTags in use. Neither is a confirmed trigger |

**Compatibility:** The current app requires Android 17 or later and a one-time
[ADB setup](#install-and-grant-permissions) in the personal profile. Automatic reconnection
is specific to the Buds4 Pro. For other headsets, reconnect manually after
the cycle. The recovery sequence has only been verified on the setup above.

## Similar reports from other users

These reports describe similar symptoms, not necessarily the same controller
error. They are useful for comparing what works and what fails.

- [Samsung Community: S23+ Bluetooth not working for phone calls](https://community.samsung.com/uk/conversations/galaxy-s23-series/s23-bluetooth-not-working-for-phone-calls/eu_7204156)
  - Music works, but calls fail with multiple headsets.
- [r/galaxybuds: Buds Pro connected but call sound comes from the phone](https://www.reddit.com/r/galaxybuds/comments/mas517/buds_pro_dont_work_during_calls_sound_from_phone/)
  - WhatsApp and Discord show the earbuds as the output even when the phone speaker is playing.
- [Microsoft Q&A: Teams on Android audio not coming through a Bluetooth headset](https://learn.microsoft.com/en-us/answers/questions/5958553/microsoft-team-on-android-audio-not-coming-through)
  - The caller can be heard by others but intermittently can't hear them through the headset.
- [XDA Forums: Bluetooth calls issue](https://xdaforums.com/t/bluetooth-calls-issue.4651271/)
  - Media worked but cellular and WhatsApp calls were silent. The author reported a hardware repair, illustrating why similar symptoms alone aren't a diagnosis.

## Using BT Restore

Tap **Fix BT calls** on the home screen or **Restore** on the monitoring
notification. Keep the screen open until the result appears. The app saves
the Bluetooth scanning setting, pauses scanning, turns Bluetooth off for
10 seconds, turns it on again and restores scanning. The tested run took
about 16 seconds.

Starting with `1.0-alpha.2`, the app only requests automatic reconnection
if the linked Buds4 Pro had a Bluetooth Classic connection before the cycle.
If they were disconnected, the app skips the wait and reports that Bluetooth
was restored. **Reconnect Buds only** still requests a connection on demand.
If the Buds fail to reconnect after a successful cycle, the app reports
that separately from a Bluetooth reset failure.

The app checks the hands-free connection. It doesn't test speech in either direction.
The monitoring notification shows the latest run result until the service restarts.

**Privacy:** all Bluetooth accessories disconnect temporarily. A live call
may go to the phone speaker. For privacy, leave the call before restoring.
If interrupted, reopen BT Restore to finish restoring the saved settings.

Open **BT Restore** from the app drawer for **Reconnect Buds only** (no
Bluetooth cycle), **Stop monitoring**, or to add the shortcut again. The
app does not need a cable, USB debugging or an internet connection to run.

### What the monitor can detect

The visible foreground service listens for Android hands-free audio events.
It warns if a voice connection goes from connecting to disconnected, no
successful connection follows within 3 seconds, and Android still reports a
call or communication session. It never initiates recovery automatically.
The warning is a best-effort signal, not a diagnosis of controller error 0x0A.
An incorrect route without a connection attempt, or silence on a connected
link, may not produce a warning. Use the persistent Restore action if needed.

Monitoring is enabled by default and registered to start after boot and
unlock. Stop monitoring disables that startup. Android can still stop the
service; if its notification disappears, reopen the app and check notification
permissions. No call audio, contacts, messages or work-profile access is needed.

### Build from source (recommended)

**Read before you run.** Check the [permissions](./AndroidManifest.xml),
[recovery code](./MainActivity.java), [notification monitor](./CallMonitor.java)
and [build script](./build.sh). The script runs on your computer.
**Harmful code is still harmful even if you compile it yourself.**

Ask your AI coding agent to double-check the code before you run anything.
Have it explain what the build script does on your computer and which phone
settings the app reads or changes. Ask it to point to the relevant lines
without running the code. An agent can miss problems too. If you're unsure,
[use the manual workaround](#manual-recovery-without-rebooting).

On macOS, install Java 17, Android SDK command-line tools, platform
`platforms;android-37.0` and build tools `build-tools;37.0.0`. The script
defaults to the Homebrew SDK; otherwise set `ANDROID_HOME`. From the
repository root, run:

```sh
bash build.sh
```

This creates `BT-Restore.apk`. Keep the signing key and password generated
under `~/.android/btrestore` private and back them up for future updates.
Android normally requires uninstalling before switching between builds
signed with different keys.

<details>
<summary>Prebuilt APK (not recommended)</summary>

Only use my prebuilt APK if you have an independent reason to trust me
with this level of access. **A checksum published alongside an APK does
not prove that the APK is safe or matches the source code.**

If you choose this route, download `BT-Restore.apk` and `BT-Restore.apk.sha256`
from [GitHub Releases](https://github.com/antimirov/android-bluetooth-call-fix/releases).
On macOS, run `shasum -a 256 -c BT-Restore.apk.sha256` from the download
directory to check for corruption. The first prerelease uses this SHA-256
signing certificate fingerprint:

```text
8ff79ce67ed88a859474fcf043dc3c7f7806c135268e86dadbf1e8c306ae091e
```

</details>

### Install and grant permissions

Use Android SDK Platform Tools and authorize USB debugging. These commands
assume the personal profile is user 0. **Only grant `WRITE_SECURE_SETTINGS`
to a build you trust.** Android does not limit this permission to the one
setting BT Restore uses.

```sh
adb -d install --user 0 -r BT-Restore.apk
adb -d shell pm grant --user 0 local.btrestore android.permission.BLUETOOTH_CONNECT
adb -d shell pm grant --user 0 local.btrestore android.permission.WRITE_SECURE_SETTINGS
adb -d shell pm grant --user 0 local.btrestore android.permission.POST_NOTIFICATIONS
```

The app uses the secure-settings grant for `ble_scan_always_enabled` only.
To revoke it, stop
monitoring, wait until any restore finishes and run
`adb -d shell pm revoke --user 0 local.btrestore android.permission.WRITE_SECURE_SETTINGS`.
The automated cycle will no longer work. Uninstalling also removes app grants.

For initial setup, connect the Buds for calls, open BT Restore, tap **Link
Buds4 Pro**, approve the Android companion prompt, then **Add one-tap shortcut**.
Only connected hands-free devices are considered to avoid duplicate saved
pairings. Reconnection uses Android's [BluetoothDevice.connect](https://developer.android.com/reference/android/bluetooth/BluetoothDevice#connect())
with companion approval. The build deliberately targets API 32 for Android's
[Bluetooth power control compatibility](https://developer.android.com/reference/android/bluetooth/BluetoothAdapter#disable()).
Future Android or Samsung updates may change these behaviors.

## Manual recovery without rebooting

This temporarily disconnects **all** Bluetooth accessories. Do it somewhere
private: call audio may switch to the loudspeaker. Avoid doing this while
relying on a Bluetooth key or another essential device.

1. Search Settings for **Bluetooth scanning** (under Location services).
   Note its original value and turn it off. This is separate from Bluetooth.
2. Turn Bluetooth off, wait about 10 seconds, then turn it on.
3. Restore Bluetooth scanning to its original value.
4. In Settings > Connections > Bluetooth, reconnect the headset manually if
   needed. Select them in the call.

This sequence worked once via ADB. A normal Bluetooth toggle alone did not.
No pairing or network settings were reset. The trigger for recurrence is
unknown; this is a workaround, not a permanent fix.

## Check without calling anyone

In work Teams, use Calendar > Meet now > Join now with device audio, mic
muted and camera off. Do not invite anyone or start from a group or channel.
Select the Buds. While still in the meeting, run on the USB-connected Mac
with USB debugging authorized:

```sh
adb -d shell dumpsys audio | grep -E '^ *(Active communication device:|Bluetooth SCO on,|mScoAudioState:)' | sed 's/ addr:.*//'
adb -d shell dumpsys bluetooth_manager | awk '/^Profile: / {h=($2=="HeadsetService")} h && /mCurrentState:|mAudioState:/'
```

For these Buds, success meant `type:bt_sco_hs`, `requested: true, applied: true`
and one headset in `AudioOn` (`mAudioState: 12`). Failure showed `earpiece`
or `speaker` and inactive SCO. Inactive SCO is normal outside a call.
This checks the voice route, not audible speech or microphone quality.

## Diagnostic evidence from the Galaxy S23 Ultra

The phone's audio service, Bluetooth logs and controller events showed
the following sequence:

- **WhatsApp:** Android attempted Bluetooth SCO (the hands-free voice link),
  switched to earpiece then speaker, and failed to return to Bluetooth.
- **Teams:** A solo meeting reproduced the same `HFSCO-SCO fail reason 10(2)`.
  The controller accepted setup commands but returned HCI status
  [0x0A, Synchronous Connection Limit to a Device Exceeded](https://www.bluetooth.com/wp-content/uploads/Files/Specification/HTML/Core_v7.0/out/en/architecture,-change-history,-and-conventions/controller-error-codes.html)
  on completion. No active voice link was reported. Codec fallback to
  mSBC and CVSD did not help.
- **Ordinary toggle:** Turning Bluetooth off and on left its process running.
  After reconnecting the Buds, the same failures continued.
- **Scanning paused:** With `ble_scan_always_enabled` temporarily set to `0`, the off/on
  cycle restarted `com.android.bluetooth` and logged `HciLayer::reset is completed`.
  Low Energy had already restarted by the time the adapter was sampled.
  Bluetooth and scanning were both restored to on.
- **Voice link restored:** Android and the headset service confirmed call audio on the Buds
  in the same Teams meeting, with two hands-free devices connected.
- **App test:** A notification-initiated cycle restarted Bluetooth, completed
  the controller reset and restored scanning. Watch5 reconnected first;
  BT Restore explicitly requested the Buds connection. Both Buds call and
  media profiles connected. Earlier toggles showed no equivalent Buds
  connection request until manual selection. The reason is not logged.
- **Monitor test:** A new solo Teams call established a voice link. The monitor saw
  disconnected -> connecting -> connected -> disconnected, with no false
  warning. A real failure with the monitor running and a full phone reboot
  have not yet been tested.
- **WhatsApp call after recovery:** On an outgoing call, I heard the other
  caller through the Buds4 Pro, not the phone speaker, and they could hear me.

### Possible triggers

The retained history shows 62 failure records including retries, not 62
calls. Both Watch5 and Buds4 Pro voice attempts failed before the reset
and succeeded afterward. This favors a shared phone-side fault. The oldest
retained attempt was already failing, so these logs cannot identify the
first trigger. [SmartTags use BLE](https://www.samsung.com/africa_en/mobile-accessories/galaxy-smarttag2-black-ei-t5600bbegza/),
not hands-free voice links. Nothing here establishes a tag-count limit or
rules out an indirect firmware interaction. Pausing scanning allowed the
controller to restart; that does not show scanning caused the problem.

For the next recurrence, note the last successful call, any watch or car
audio switch, and whether you were near the tags. To isolate the watch,
optionally turn off just its Calls profile for a comparable period of normal
use, leaving the Buds and tags unchanged. This disables taking calls on the
watch during the test. Restore it afterward. A failure without watch calls
would show that profile is not required to trigger the problem.

## Report a similar problem

If you've tried this workaround, [open an issue](https://github.com/antimirov/android-bluetooth-call-fix/issues)
with your phone model, Android and firmware versions, headset, calling app,
and whether another hands-free device was connected. Include whether media
worked, whether an ordinary Bluetooth toggle helped, and whether pausing
scanning first made a difference. Reports where it **didn't** work are useful too.

If it recurs, note the time and submit a Samsung Members Bluetooth error
report with system logs before cycling Bluetooth. Avoid posting raw logs
publicly. Disable USB debugging when finished if it is no longer needed.