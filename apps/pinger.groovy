/**
 *  Pinger
 *
 *  Copyright 2026 usepinger
 *
 *  Licensed under the MIT License.
 *
 *  Sends scheduled heartbeats to Pinger (https://usepinger.com), identified by
 *  your Device ID, so you get alerted if your Hubitat hub misses a ping window.
 *  The ping interval is set on usepinger.com and returned by the server with
 *  each ping response.
 */

import groovy.json.JsonOutput

definition(
    name: "Pinger",
    namespace: "usepinger",
    author: "usepinger",
    description: "Sends scheduled heartbeats, identified by your Device ID, to Pinger (usepinger.com) so you get alerted if your Hubitat hub misses a window.",
    category: "Utility",
    iconUrl: "",
    iconX2Url: "",
    iconX3Url: "",
    importUrl: "https://raw.githubusercontent.com/usepinger/hubitat/main/apps/pinger.groovy",
    documentationLink: "https://github.com/usepinger/hubitat#readme",
    singleThreaded: true
)

preferences {
    page(name: "mainPage")
}

def mainPage() {
    dynamicPage(name: "mainPage", title: "Pinger", install: true, uninstall: true) {
        section("Status") {
            if (state.halted) {
                paragraph "<b>Pinging is paused.</b> Pinger rejected this hub's Device ID (HTTP ${state.haltStatus ?: '401/403'}). Verify your Device ID, then click Done to resume pinging."
            }
            if (state.lastPingTime) {
                paragraph "<b>Last ping:</b> ${state.lastPingTime}"
                paragraph "<b>Result:</b> ${state.lastPingStatus ?: 'Unknown'}"
                paragraph "<b>HTTP status:</b> ${state.lastHttpStatus ?: 'n/a'}"
            } else {
                paragraph "No ping has been sent yet."
            }
            paragraph "<b>Current interval:</b> ${intervalSummary()}"
        }
        section("Settings") {
            input name: "deviceId", type: "text", title: "Device ID", required: true
            paragraph "Enter the Device ID for this hub from <a href='https://usepinger.com' target='_blank'>usepinger.com</a>. The ping interval is set on usepinger.com."
        }
        section("Test") {
            input name: "btnTestPing", type: "button", title: "Send Test Ping Now"
            if (state.testPingRequested) {
                paragraph "Test ping sent. Close and reopen this page to see the latest status."
            }
        }
        section("Logging") {
            input name: "logEnable", type: "bool", title: "Enable debug logging (auto-disables after 30 min)", defaultValue: false
        }
    }
}

def installed() {
    log.info "Pinger installed"
    unschedule()
    clearHalt()
    initialize()
}

def updated() {
    log.info "Pinger updated"
    unschedule()
    clearHalt()
    initialize()
}

def uninstalled() {
    log.info "Pinger uninstalled"
    unschedule()
}

def initialize() {
    Integer interval = currentInterval()
    schedulePings(interval)
    if (logEnable) {
        log.info "Pinger debug logging enabled; will disable automatically in 30 minutes"
        runIn(1800, "logsOff")
    }
    state.remove("testPingRequested")
    if (currentDeviceId()) {
        // Check in right away so the server's configured interval is picked up.
        sendPing()
    }
}

private void clearHalt() {
    if (state.halted) {
        log.info "Pinger settings saved; resuming scheduled pings"
    }
    state.halted = false
    state.haltStatus = null
}

private void haltPinging(Integer status) {
    unschedule()
    state.halted = true
    state.haltStatus = status
    state.lastPingStatus = "Halted (HTTP ${status}): Invalid or unauthorized Device ID"
    state.lastHttpStatus = status.toString()
    log.warn "Pinger halted after HTTP ${status}. Check your Device ID and click Done/Update to resume."
}

def logsOff() {
    log.info "Pinger debug logging disabled"
    app.updateSetting("logEnable", [value: "false", type: "bool"])
}

private String pingUrl() {
    return "https://usepinger.com/api/v1/ping"
}

private Integer defaultIntervalSeconds() {
    return 300
}

private Integer minIntervalSeconds() {
    return 60
}

private Integer maxIntervalSeconds() {
    return 86400
}

private String currentDeviceId() {
    return settings.deviceId?.toString()?.trim() ?: null
}

private Integer clampInterval(value) {
    Integer seconds = null
    try {
        if (value != null) {
            BigDecimal n = new BigDecimal(value.toString().trim())
            if (n > 0) seconds = Math.round(n.doubleValue()) as Integer
        }
    } catch (Exception ignored) {
        seconds = null
    }
    if (seconds == null) return null
    if (seconds < minIntervalSeconds()) seconds = minIntervalSeconds()
    if (seconds > maxIntervalSeconds()) seconds = maxIntervalSeconds()
    return seconds
}

private Integer currentInterval() {
    return clampInterval(state.pingIntervalSeconds) ?: defaultIntervalSeconds()
}

private String formatDuration(Integer seconds) {
    if (seconds % 3600 == 0) {
        Integer h = (seconds / 3600) as Integer
        return h == 1 ? "1 hour" : "${h} hours"
    }
    if (seconds % 60 == 0) {
        Integer m = (seconds / 60) as Integer
        return m == 1 ? "1 minute" : "${m} minutes"
    }
    return "${seconds} seconds"
}

private String intervalSummary() {
    Integer seconds = currentInterval()
    String source = clampInterval(state.pingIntervalSeconds) ? "from Pinger" : "default until Pinger responds"
    return "Every ${formatDuration(seconds)} (${source})"
}

def schedulePings(Integer intervalSeconds) {
    Integer interval = clampInterval(intervalSeconds) ?: defaultIntervalSeconds()
    runIn(interval, "sendPing", [overwrite: true])
    state.nextScheduleSummary = intervalSummary()
    logDebug "Scheduled next ping in ${formatDuration(interval)}"
}

def appButtonHandler(String btn) {
    switch (btn) {
        case "btnTestPing":
            logDebug "Test ping requested"
            state.testPingRequested = true
            sendPing()
            break
        default:
            logDebug "Unhandled button: ${btn}"
    }
}

def sendPing() {
    if (state.halted == true) {
        logDebug "Pinging is halted after HTTP ${state.haltStatus}; skipping ping until settings are saved (Done/Update)"
        return
    }
    // Re-arm the timer first so the schedule keeps running even if the request fails.
    Integer interval = currentInterval()
    runIn(interval, "sendPing", [overwrite: true])

    String id = currentDeviceId()
    if (!id) {
        state.lastPingTime = utcNow()
        state.lastPingStatus = "Not sent: Device ID is missing"
        state.lastHttpStatus = "n/a"
        log.warn "Pinger: Device ID is not set; ping skipped"
        return
    }
    Map payload = [
        deviceId       : id,
        source         : "hubitat",
        hubId          : location?.hub?.id?.toString(),
        firmwareVersion: location?.hub?.firmwareVersionString,
        timestamp      : utcNow()
    ]
    Map params = [
        uri               : pingUrl(),
        contentType       : "application/json",
        requestContentType: "application/json",
        timeout           : 15,
        headers           : [
            "X-Device-Id"  : id,
            "Authorization": "Bearer ${id}"
        ],
        body              : JsonOutput.toJson(payload)
    ]
    logDebug "Sending ping to ${pingUrl()}"
    try {
        asynchttpPost("handlePingResponse", params)
    } catch (Exception e) {
        state.lastPingTime = utcNow()
        state.lastPingStatus = "Request error: ${e.message}"
        state.lastHttpStatus = "n/a"
        log.error "Pinger: could not send ping: ${e.message}"
    }
}

def handlePingResponse(response, data) {
    if (state.halted == true) {
        logDebug "Pinging is halted; ignoring ping response"
        return
    }
    state.lastPingTime = utcNow()
    Integer status = null
    String errorMessage = null
    try {
        if (response != null && !response.hasError()) {
            status = response.getStatus() as Integer
        } else if (response != null) {
            status = response.getStatus() as Integer
            errorMessage = response.getErrorMessage()
        }
    } catch (Exception e) {
        errorMessage = e.message
    }
    state.lastHttpStatus = status != null ? status.toString() : "n/a"
    if (status != null && status >= 200 && status < 300) {
        state.lastPingStatus = "OK"
        logDebug "Ping succeeded (HTTP ${status})"
        applyServerInterval(response)
    } else if (status == 401 || status == 403) {
        haltPinging(status)
    } else {
        state.lastPingStatus = "Failed" + (errorMessage ? ": ${errorMessage}" : "")
        log.warn "Pinger: ping failed (HTTP ${state.lastHttpStatus})${errorMessage ? ': ' + errorMessage : ''}"
    }
    state.nextScheduleSummary = intervalSummary()
}

private void applyServerInterval(response) {
    def json = null
    try {
        json = response.getJson()
    } catch (Exception e) {
        logDebug "Could not parse ping response as JSON: ${e.message}"
        return
    }
    if (!(json instanceof Map)) return
    Integer newInterval = clampInterval(json.pingIntervalSeconds)
    if (newInterval == null) return
    Integer previous = clampInterval(state.pingIntervalSeconds)
    state.pingIntervalSeconds = newInterval
    if (previous != newInterval) {
        logDebug "Ping interval from Pinger: ${formatDuration(newInterval)}"
        runIn(newInterval, "sendPing", [overwrite: true])
    }
}

private String utcNow() {
    return new Date().format("yyyy-MM-dd'T'HH:mm:ss'Z'", TimeZone.getTimeZone("UTC"))
}

private void logDebug(msg) {
    if (logEnable) log.debug "Pinger: ${msg}"
}
