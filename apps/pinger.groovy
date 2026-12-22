/**
 *  Pinger
 *
 *  Version: 0.2.7
 *  Source:  https://github.com/usepinger/hubitat/blob/main/apps/pinger.groovy
 *
 *  Copyright 2026 usepinger
 *
 *  Licensed under the MIT License.
 *
 *  Sends scheduled heartbeats to Pinger (https://usepinger.com), identified by
 *  your Device ID, so you get a notification if your Hubitat hub misses a ping window.
 *  The ping interval is set on usepinger.com and returned by the server with
 *  each ping response.
 */

import groovy.json.JsonOutput

definition(
    name: "Pinger",
    namespace: "usepinger",
    author: "usepinger",
    description: "Sends scheduled heartbeats, identified by your Device ID, to Pinger (usepinger.com) so you get a notification if your Hubitat hub misses a window.",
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
            if (state.testPingMessage) {
                paragraph state.testPingMessage
            }
        }
        section("Logging") {
            input name: "logEnable", type: "bool", title: "Enable debug logging (auto-disables after 30 min)", defaultValue: false
        }
        section("About") {
            paragraph "Pinger version ${appVersion()} · <a href='${sourceUrl()}' target='_blank' rel='noopener noreferrer'>View source on GitHub</a>"
        }
    }
}

// Keep in sync with the "Version:" line in the header comment and with
// "version" in packageManifest.json.
private String appVersion() {
    return "0.2.7"
}

// Keep in sync with the "Source:" line in the header comment.
private String sourceUrl() {
    return "https://github.com/usepinger/hubitat/blob/main/apps/pinger.groovy"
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
    state.remove("testPingMessage")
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
    return "https://ping.usepinger.com/v1/ping"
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
            sendTestPingSync()
            break
        default:
            logDebug "Unhandled button: ${btn}"
    }
}

// Manual "Send Test Ping Now" only. Unlike scheduled pings, this waits for the
// response so the page shows the result as soon as it re-renders. It does not
// touch the schedule, and while pinging is halted it sends nothing: scheduled
// pings resume only when settings are saved (Done/Update).
def sendTestPingSync() {
    if (state.halted == true) {
        state.testPingMessage = "Test ping not sent: pinging is paused after HTTP ${state.haltStatus ?: '401/403'}. Verify your Device ID, then click Done to resume pinging."
        logDebug "Test ping skipped because pinging is halted"
        return
    }
    String id = currentDeviceId()
    if (!id) {
        state.lastPingTime = utcNow()
        state.lastPingStatus = "Not sent: Device ID is missing"
        state.lastHttpStatus = "n/a"
        state.testPingMessage = "Test ping not sent: Device ID is missing."
        log.warn "Pinger: Device ID is not set; test ping skipped"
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
    logDebug "Sending test ping to ${pingUrl()}"
    try {
        httpPost(params) { resp ->
            Integer status = null
            try {
                status = resp?.status as Integer
            } catch (Exception ignored) {
                status = null
            }
            def data = null
            try {
                data = resp?.data
            } catch (Exception ignored) {
                data = null
            }
            recordTestPingResult(status, data, null)
        }
    } catch (Exception e) {
        // Hubitat's httpPost throws on non-2xx responses; read the status off the exception.
        Integer status = null
        def data = null
        try {
            if (e.hasProperty('statusCode') && e.statusCode != null) {
                status = e.statusCode as Integer
            }
            if (e.hasProperty('response') && e.response != null) {
                if (status == null && e.response.hasProperty('status')) {
                    status = e.response.status as Integer
                }
                data = e.response.data
            }
        } catch (Exception ignored) {
            // Keep whatever status was read.
        }
        recordTestPingResult(status, data, e.message)
    }
}

private void recordTestPingResult(Integer status, data, String errorMessage) {
    state.lastPingTime = utcNow()
    state.lastHttpStatus = status != null ? status.toString() : "n/a"
    if (status != null && status >= 200 && status < 300) {
        state.lastPingStatus = "OK"
        state.testPingMessage = "Test ping succeeded (HTTP ${status})."
        logDebug "Test ping succeeded (HTTP ${status})"
        applyServerIntervalData(data)
    } else if (status == 401 || status == 403) {
        haltPinging(status)
        state.testPingMessage = "Test ping failed (HTTP ${status}): invalid or unauthorized Device ID. Scheduled pings are paused."
    } else if (status != null) {
        state.lastPingStatus = "Failed (HTTP ${status})"
        state.testPingMessage = "Test ping failed (HTTP ${status})."
        log.warn "Pinger: test ping failed (HTTP ${status})"
    } else {
        state.lastPingStatus = "Request error: ${errorMessage ?: 'no response'}"
        state.testPingMessage = "Test ping failed: ${errorMessage ?: 'no response from Pinger'}."
        log.error "Pinger: test ping failed: ${errorMessage}"
    }
}

private void applyServerIntervalData(data) {
    def json = data
    try {
        if (json instanceof String) {
            json = new groovy.json.JsonSlurper().parseText(json)
        }
    } catch (Exception e) {
        logDebug "Could not parse test ping response as JSON: ${e.message}"
        return
    }
    if (!(json instanceof Map)) return
    Integer newInterval = clampInterval(json.pingIntervalSeconds)
    if (newInterval == null) return
    Integer previous = clampInterval(state.pingIntervalSeconds)
    state.pingIntervalSeconds = newInterval
    if (previous != newInterval) {
        logDebug "Ping interval from Pinger: ${formatDuration(newInterval)}"
        if (state.halted != true) {
            runIn(newInterval, "sendPing", [overwrite: true])
        }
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
