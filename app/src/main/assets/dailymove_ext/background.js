/*
 * background.js — the extension's privileged half.
 *
 * Two jobs:
 *   1. cancel requests to third-party ad, bidder and tracker hosts before
 *      they leave the device;
 *   2. tell the app how many it cancelled, and take the "block ads" switch
 *      from it, over one long-lived native port.
 *
 * Video ads: Dailymotion's player loads Google IMA (imasdk.googleapis.com)
 * and runs a Prebid header-bidding round against the SSP hosts below; the
 * winning VAST creative is fetched from doubleclick / 2mdn. With those hosts
 * gone the player's ad request fails and it falls straight through to the
 * content — the same approach uBlock lists use for Dailymotion.
 *
 * DO NOT add dailymotion.com, dmcdn.net, dm-event.net (first-party pages),
 * neon-ssr.dailymotion.com or oauth2.dailymotion.com to the list: the site,
 * the video CDN, the player and login are built on that infrastructure and
 * blocking it breaks playback or the app outright. The webed.* event-bus
 * hosts below are pure telemetry beacons and are safe to drop.
 */
"use strict";

var BLOCKED_HOSTS = [
  /* --- Google ad / IMA stack (preroll + VAST) --- */
  "doubleclick.net",
  "googlesyndication.com",
  "googletagservices.com",
  "googleadservices.com",
  "googletagmanager.com",
  "google-analytics.com",
  "analytics.google.com",
  "adservice.google.com",
  "imasdk.googleapis.com",
  "2mdn.net",
  "admob.com",
  "app-measurement.com",

  /* --- Dailymotion pure-telemetry beacons --- */
  "webed.dm-event.net",
  "pebed.dm-event.net",
  "webed.dailymotionbus.com",
  "webed.stg.dm.gg",
  "report.dailymotion.com",

  /* --- Page analytics (Piano) --- */
  "pbstck.com",

  /* --- Prebid / SSP / bidder hosts seen on a Dailymotion video page --- */
  "pubmatic.com",
  "inmobi.com",
  "adform.net",
  "casalemedia.com",
  "amazon-adsystem.com",
  "rubiconproject.com",
  "openx.net",
  "criteo.com",
  "criteo.net",
  "outbrain.com",
  "taboola.com",
  "mgid.com",
  "teads.tv",
  "adnxs.com",
  "appnexus.com",
  "sharethrough.com",
  "sonobi.com",
  "yieldlab.net",
  "adition.com",
  "improvedigital.com",
  "thirtythreeacross.com",
  "33across.com",
  "yieldmo.com",
  "smartadserver.com",
  "adsrvr.org",
  "mediavine.com",
  "media.net",
  "cpmstar.com",
  "creativecdn.com",
  "crwdcntrl.net",
  "3lift.com",
  "bidswitch.net",
  "aniview.com",
  "bidotree.com",
  "id5-sync.com",
  "lijit.com",
  "agencyrtb.com",
  "fluct.me",
  "nativery.com",
  "vrtcal.com",
  "mooteme.com",
  "mnsmkewater.com",
  "adespresso.com",
  "vmwuejsde.com",
  "s1qwfs75e4c.com",
  "ysxztlipk.com",
  "nextmillmedia.com",
  "seedtag.com",
  "seedtag.io",
  "onetag.com",
  "trustx.org",
  "adsafeprotected.com",
  "doubleverify.com",
  "moatads.com",
  "ads.yahoo.com"
];

var hosts = new Set(BLOCKED_HOSTS);

var enabled = true;
var blocked = 0;
var port = null;

function send(msg) {
  try {
    if (port) port.postMessage(msg);
  } catch (e) { /* the app may not have registered its delegate yet */ }
}

function connect() {
  try {
    port = browser.runtime.connectNative("dailymove");
  } catch (e) {
    port = null;
    setTimeout(connect, 1000);
    return;
  }
  port.onMessage.addListener(function (msg) {
    if (msg && msg.cmd === "blocking") enabled = !!(msg.arg && msg.arg.enabled);
  });
  port.onDisconnect.addListener(function () {
    port = null;
    setTimeout(connect, 1000);
  });
}

/* True when [host] is listed outright or is a subdomain of a listed domain. */
function blockedHost(host) {
  if (hosts.has(host)) return true;
  var rest = host;
  for (;;) {
    var dot = rest.indexOf(".");
    if (dot < 0) return false;
    rest = rest.slice(dot + 1);
    if (hosts.has(rest)) return true;
    if (rest.indexOf(".") < 0) return false;
  }
}

function shouldBlock(url) {
  var u;
  try {
    u = new URL(url);
  } catch (e) {
    return false;
  }
  if (u.protocol !== "https:" && u.protocol !== "http:") return false;
  return blockedHost(u.hostname.toLowerCase());
}

browser.webRequest.onBeforeRequest.addListener(
  function (d) {
    if (enabled && shouldBlock(d.url)) {
      blocked++;
      send({ type: "blocked", count: blocked });
      return { cancel: true };
    }
    return {};
  },
  { urls: ["<all_urls>"] },
  ["blocking"]
);

connect();
