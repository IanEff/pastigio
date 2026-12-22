# pastigio

A Pastigio photo frame that boots into the Heap's Grafana. It was a Hanukkah gift that wanted a phone app; now it shows what Recursers have running, for the Recurse Center hub.

The part that carries weight is Heap Wall, a one-activity Android app around Firefox's engine. The scripts install it and undo it. The dashboards aren't here: they live in heap-k8s, `platform/monitoring/manifests/dashboards.yaml`, where a merge to `main` deploys them.

## Set up a frame

You need a Mac with `adb`, JDK 21, a rooted ZC002 on USB ([docs/frame.md](docs/frame.md) covers rooting), and the password of a Viewer-only Grafana user.

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@21
scripts/get-sdk.sh
WALL_PASSWORD='...' scripts/setup.sh
```

`scripts/undo.sh` puts Frameo back. It hasn't been run on the frame yet.

To show another page:

```sh
adb shell "am start -n com.ianeff.wall/.WallActivity --es url 'https://...'"
```

Automatic login works only on `grafana.k8s.cluster.recurse.com`, the host named in `app/src/main/assets/login/manifest.json`.

## At the frame

Hold two fingers still for a second and a half, a couple of inches apart. The menu has Reload, Android Settings, and Frameo's app page. The frame has no Back or Home button, so Heap Wall returns by itself after five minutes in Settings.

## What Heap Wall does

| Situation | What it does |
|---|---|
| The page won't load | Shows "Waiting for the dashboard…" and retries every 5 seconds |
| The certificate is refused | Reads the time from the dashboard's server over plain HTTP and sets the clock as root |
| Grafana shows its login page | Signs in with the saved user, once per page load; five bad passwords lock the account for about five minutes |
| The page process crashes or is killed | Reopens it |
| Nothing is wrong | Reloads every hour |

The clock row exists because a power cut resets the frame to January 1, 2025, before Grafana's certificate was issued. Android's own time sync fixes that on some boots and skips others; I don't know why.

GeckoView is pinned at 143 because that is the last version for Android 6. It gets no more security updates, so the app is for one trusted page. The frame's own WebView, version 106, can't start Grafana 13.

## Known trouble

- One load left every panel on "idle" and "No data" while Grafana had data. Reloading fixed it. The cause is unknown; `adb logcat | grep GeckoConsole` during the next one might say.
- A cold load of the Readout takes 75 to 100 seconds.
- `com.adups.fota`, the vendor's firmware updater, is still enabled.
