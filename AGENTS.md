# Agent instructions

## Versioning

- Whenever the version in `packageManifest.json` is bumped, update the version in the header of `apps/pinger.groovy`, and any version shown on the app page (the `appVersion()` helper in `apps/pinger.groovy`), in the same change.
- The header of `apps/pinger.groovy` must show the current version along with the source link https://github.com/usepinger/hubitat/blob/main/apps/pinger.groovy (also returned by the `sourceUrl()` helper).
- Keep the source link pointed at the main branch file URL, with no commit hash.

## Standing Pinger rules

- Always differentiate the "client" / "Pinger client" (the thing that sends pings on a timer) from the "notifier" (the thing that receives notifications after a missed window); never use the terms interchangeably. Always say "Pinger client" rather than singling out Hubitat unless the context is specifically about Hubitat.
- In UI copy, docs, and messaging use "notification" / "notifications", never "alert" / "alerts".
- The per-device credential is called "Device ID" and is always displayed and accepted as plain text, never masked.
- The 6-character single-use mobile login code is called "Login Code".
- The first paid tier is named "Basic", never "Pro".
- Receiving HTTP 401 or 403 from the ping endpoint must immediately halt scheduled pings until the user saves settings again.
- The ping interval is only ever configured on the website, never as a client-side setting.
