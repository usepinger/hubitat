# Pinger for Hubitat

Pinger for Hubitat is a Hubitat Elevation app that sends scheduled heartbeats ("pings") to [Pinger](https://usepinger.com). Each ping identifies your hub with its Device ID. If your hub stops checking in for longer than its expected window, Pinger sends you a notification, so a hub that is powered off, frozen, or cut off from the internet doesn't go unnoticed.

## Features

- Only one setting: your Device ID
- Built-in Pinger endpoint (`https://ping.usepinger.com/v1/ping`); nothing to configure
- Ping interval set on usepinger.com: the server returns `pingIntervalSeconds` with each ping response, and the hub reschedules itself automatically (default: every 5 minutes until the first response)
- Device ID sent in the `X-Device-Id` and `Authorization: Bearer` headers and in the JSON body
- Non-blocking `asynchttpPost` requests, so the hub isn't held up waiting on the network
- Status on the app page: last ping time (UTC), result, HTTP status, and current schedule
- **Send Test Ping Now** button to check your settings right away
- Debug logging that turns itself off after 30 minutes

## Installation (Hubitat Package Manager)

First, open **Apps** on your hub and open **Hubitat Package Manager**. If you don't have it, install it from [Hubitat Package Manager](https://hubitatpackagemanager.hubitatcommunity.com/).

There are two ways to install Pinger with HPM. They use **different URLs**, so check which one you're using:

| Method | Where in HPM | URL to paste |
| --- | --- | --- |
| Install from a URL | **Install** → **From a URL** | `https://raw.githubusercontent.com/usepinger/hubitat/main/packageManifest.json` |
| Add as a Custom Repository | **Package Manager Settings** → **Add a Custom Repository** | `https://raw.githubusercontent.com/usepinger/hubitat/main/repository.json` |

> **Note:** Do not paste `packageManifest.json` into **Add a Custom Repository**. Custom Repositories need `repository.json`, which lists the packages. If you paste the manifest there, HPM won't show Pinger in search or **Browse by Tags**.

### Option 1: Install from a URL

1. In HPM, choose **Install**, then **From a URL**.
2. Paste this package manifest URL and click **Next**:

   ```
   https://raw.githubusercontent.com/usepinger/hubitat/main/packageManifest.json
   ```

3. Accept the license, finish the install, and let HPM open the new app to configure it. If it doesn't, go to **Apps**, click **Add User App**, and choose **Pinger**.

### Option 2: Add as a Custom Repository

Adding the repository makes `usepinger` show up in HPM search and **Browse by Tags**, and lets HPM offer updates later.

1. In HPM, open **Package Manager Settings**, then choose **Add a Custom Repository**.
2. Paste this repository URL and save it:

   ```
   https://raw.githubusercontent.com/usepinger/hubitat/main/repository.json
   ```

3. Go back to the HPM main menu, choose **Install**, then either:
   - **Search by Keywords** and search for `ping`, `Pinger`, or `usepinger`, or
   - **Browse by Tags** and look under **Monitoring**, **Cloud**, or **Tools & Utilities**.
4. Select **Pinger**, accept the license, finish the install, and let HPM open the new app to configure it. If it doesn't, go to **Apps**, click **Add User App**, and choose **Pinger**.

### Manual installation

1. Go to **Apps Code**, click **New App**, and paste the contents of [`apps/pinger.groovy`](apps/pinger.groovy).
2. Click **Save**, then go to **Apps**, click **Add User App**, and choose **Pinger**.

## Configuration

| Setting | Description |
| --- | --- |
| **Device ID** | The Device ID for this hub from usepinger.com (required). The field is plain text. |
| **Enable debug logging** | Writes debug messages to the logs and turns itself off after 30 minutes. |

The ping interval is not set in the app. Change it for this hub on [usepinger.com](https://usepinger.com); the new interval takes effect on the hub's next successful ping.

After entering your Device ID, click **Send Test Ping Now**, then reopen the app page to check **Status**. Click **Done** to save: the app sends a ping right away and starts the schedule.

**Status** shows the last ping time (UTC), result, HTTP status, and the current interval, for example "Every 5 minutes (from Pinger)" or "Every 5 minutes (default until Pinger responds)".

## Payload

Each ping is an HTTP `POST` to `https://ping.usepinger.com/v1/ping` with `Content-Type: application/json`, the headers `X-Device-Id: <your Device ID>` and `Authorization: Bearer <your Device ID>`, and this body:

```json
{
  "deviceId": "<your Device ID>",
  "source": "hubitat",
  "hubId": "123",
  "firmwareVersion": "2.x.x.xxx",
  "timestamp": "2026-12-20T19:51:00Z"
}
```

A successful response is JSON that includes the ping interval in seconds:

```json
{
  "pingIntervalSeconds": 300
}
```

The app keeps the interval between 60 seconds and 86400 seconds (24 hours). If the response has no valid `pingIntervalSeconds`, the app keeps its current interval.

## Upgrading from 0.1.x

Version 0.2.0 removes the Endpoint URL, Ping Interval, and Hub / Monitor Label settings and renames the old credential field to **Device ID**. After updating, open the Pinger app, enter your Device ID, and click **Done**.

## License

[MIT](LICENSE) © 2026 usepinger
