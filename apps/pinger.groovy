/**
 *  Pinger
 *
 *  Copyright 2026 Mark Allan / Pinger
 *
 *  Licensed under the MIT License.
 *
 *  Sends scheduled API-key heartbeats to Pinger (https://usepinger.com) so you
 *  get alerted if your Hubitat hub misses a ping window.
 */

import groovy.json.JsonOutput

definition(
    name: "Pinger",
    namespace: "usepinger",
    author: "Mark Allan",
    description: "Sends scheduled API-key heartbeats to Pinger (usepinger.com) so you get alerted if your Hubitat hub misses a window.",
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
            if (state.lastPingTime) {
                paragraph "<b>Last ping:</b> ${state.lastPingTime}"
                paragraph "<b>Result:</b> ${state.lastPingStatus ?: 'Unknown'}"
                paragraph "<b>HTTP status:</b> ${state.lastHttpStatus ?: 'n/a'}"
            } else {
                paragraph "No ping has been sent yet."
            }
            paragraph "<b>Schedule:</b> ${state.nextScheduleSummary ?: 'Not scheduled yet (save settings with Done).'}"
        }
        section("Settings") {
            input name: "pingUrl", type: "text", title: "Pinger Endpoint URL", required: true, defaultValue: "https://usepinger.com/api/v1/ping"
            input name: "apiKey", type: "password", title: "API Key", required: true
            input name: "pingInterval", type: "enum", title: "Ping Interval", required: true, defaultValue: "5", options: [
                "1" : "Every 1 minute",
                "5" : "Every 5 minutes",
                "10": "Every 10 minutes",
                "15": "Every 15 minutes",
                "30": "Every 30 minutes",
                "60": "Every 1 hour"
            ]
            input name: "deviceName", type: "text", title: "Hub / Monitor Label (optional)", required: false, description: "Defaults to ${location?.hub?.name ?: 'the hub name'}"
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
    initialize()
}

def updated() {
    log.info "Pinger updated"
    unschedule()
    initialize()
}

def uninstalled() {
    log.info "Pinger uninstalled"
    unschedule()
}

def initialize() {
    schedulePings()
    if (logEnable) {
        log.info "Pinger debug logging enabled; will disable automatically in 30 minutes"
        runIn(1800, "logsOff")
    }
    state.remove("testPingRequested")
}

def logsOff() {
    log.info "Pinger debug logging disabled"
    app.updateSetting("logEnable", [value: "false", type: "bool"])
}

def schedulePings() {
    String interval = (settings.pingInterval ?: "5").toString()
    switch (interval) {
        case "1":
            runEvery1Minute("sendPing")
            break
        case "10":
            runEvery10Minutes("sendPing")
            break
        case "15":
            runEvery15Minutes("sendPing")
            break
        case "30":
            runEvery30Minutes("sendPing")
            break
        case "60":
            runEvery1Hour("sendPing")
            break
        case "5":
        default:
            interval = "5"
            runEvery5Minutes("sendPing")
            break
    }
    state.nextScheduleSummary = interval == "1" ? "Every 1 minute" : (interval == "60" ? "Every 1 hour" : "Every ${interval} minutes")
    logDebug "Scheduled pings: ${state.nextScheduleSummary}"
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
    String url = (settings.pingUrl ?: "https://usepinger.com/api/v1/ping").toString().trim()
    String key = settings.apiKey?.toString()
    if (!key) {
        state.lastPingTime = utcNow()
        state.lastPingStatus = "Not sent: API key is missing"
        state.lastHttpStatus = "n/a"
        log.warn "Pinger: API key is not set; ping skipped"
        return
    }
    String device = settings.deviceName?.toString()?.trim() ?: (location?.hub?.name ?: "Hubitat")
    Map payload = [
        apiKey         : key,
        source         : "hubitat",
        device         : device,
        hubId          : location?.hub?.id?.toString(),
        firmwareVersion: location?.hub?.firmwareVersionString,
        timestamp      : utcNow()
    ]
    Map params = [
        uri               : url,
        contentType       : "application/json",
        requestContentType: "application/json",
        timeout           : 15,
        headers           : [
            "X-API-Key"    : key,
            "Authorization": "Bearer ${key}"
        ],
        body              : JsonOutput.toJson(payload)
    ]
    logDebug "Sending ping to ${url} as '${device}'"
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
    } else {
        state.lastPingStatus = "Failed" + (errorMessage ? ": ${errorMessage}" : "")
        log.warn "Pinger: ping failed (HTTP ${state.lastHttpStatus})${errorMessage ? ': ' + errorMessage : ''}"
    }
}

private String utcNow() {
    return new Date().format("yyyy-MM-dd'T'HH:mm:ss'Z'", TimeZone.getTimeZone("UTC"))
}

private void logDebug(msg) {
    if (logEnable) log.debug "Pinger: ${msg}"
}
