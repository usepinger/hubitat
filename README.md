# Pinger for Hubitat

Pinger for Hubitat is a Hubitat Elevation app that sends scheduled heartbeats ("pings") to [Pinger](https://usepinger.com). Each ping carries your Pinger API key. If your hub stops checking in for longer than its expected window, Pinger alerts you, so a hub that is powered off, frozen, or cut off from the internet doesn't go unnoticed.

## Features

- Scheduled pings every 1, 5, 10, 15, or 30 minutes, or every hour (default: every 5 minutes)
- API key sent in the `X-API-Key` and `Authorization: Bearer` headers and in the JSON body
- Non-blocking `asynchttpPost` requests, so the hub isn't held up waiting on the network
- Status on the app page: last ping time (UTC), result, HTTP status, and current schedule
- **Send Test Ping Now** button to check your settings right away
- Optional hub/monitor label (defaults to the hub name)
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
| **Pinger Endpoint URL** | Where pings are sent. Defaults to `https://usepinger.com/api/v1/ping`. |
| **API Key** | Your Pinger API key (required). The field is masked. |
| **Ping Interval** | How often to send a ping: 1, 5, 10, 15, or 30 minutes, or 1 hour. |
| **Hub / Monitor Label (optional)** | Name sent as `device`. Defaults to the hub name. |
| **Enable debug logging** | Writes debug messages to the logs and turns itself off after 30 minutes. |

After entering your settings, click **Send Test Ping Now**, then reopen the app page to check **Status**. Click **Done** to save and start the schedule.

## Payload

Each ping is an HTTP `POST` with `Content-Type: application/json` and this body:

```json
{
  "apiKey": "<your API key>",
  "source": "hubitat",
  "device": "Hubitat C-8",
  "hubId": "123",
  "firmwareVersion": "2.x.x.xxx",
  "timestamp": "2026-12-20T19:51:00Z"
}
```

## License

[MIT](LICENSE) © 2026 usepinger
