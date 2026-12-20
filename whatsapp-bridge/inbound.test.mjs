import assert from "node:assert/strict";
import test from "node:test";

import { createDedupeCache, shouldHandleInbound } from "./inbound.mjs";
import { allowList } from "./rules.mjs";

const ALLOWED = allowList("919900000001");
const NOW = 1_800_000_000_000;

function baseMsg(overrides = {}) {
  return {
    key: { id: "m1", fromMe: false, remoteJid: "919900000001@s.whatsapp.net" },
    messageTimestamp: Math.floor(NOW / 1000) - 5,
    message: { imageMessage: { mimetype: "image/jpeg", fileLength: 1024 } },
    ...overrides,
  };
}

test("accepts fresh JPEG image from allow-listed sender", () => {
  const res = shouldHandleInbound(baseMsg(), ALLOWED, NOW);
  assert.equal(res.ok, true);
  assert.equal(res.sender, "919900000001");
  assert.equal(res.image.mime, "image/jpeg");
});

test("supports LID remoteJid when remoteJidAlt carries the PN", () => {
  const msg = baseMsg({
    key: { id: "m2", fromMe: false, remoteJid: "123456@lid", remoteJidAlt: "919900000001@s.whatsapp.net" },
  });
  const res = shouldHandleInbound(msg, ALLOWED, NOW);
  assert.equal(res.ok, true);
  assert.equal(res.sender, "919900000001");
  assert.equal(res.replyJid, "123456@lid");
});

test("ignores groups, fromMe, unallowed senders, non-images, and stale messages", () => {
  assert.equal(shouldHandleInbound(baseMsg({ key: { id: "g", fromMe: false, remoteJid: "123@g.us" } }), ALLOWED, NOW).reason, "group_or_broadcast");
  assert.equal(shouldHandleInbound(baseMsg({ key: { id: "s", fromMe: true, remoteJid: "919900000001@s.whatsapp.net" } }), ALLOWED, NOW).reason, "from_me");
  assert.equal(shouldHandleInbound(baseMsg({ key: { id: "u", fromMe: false, remoteJid: "919900000099@s.whatsapp.net" } }), ALLOWED, NOW).reason, "sender_not_allowed");
  assert.equal(shouldHandleInbound(baseMsg({ message: { conversation: "hi" } }), ALLOWED, NOW).reason, "not_image");
  assert.equal(shouldHandleInbound(baseMsg({ messageTimestamp: Math.floor(NOW / 1000) - 300 }), ALLOWED, NOW).reason, "stale");
});

test("dedupe cache rejects duplicates and bounds size", () => {
  const cache = createDedupeCache(2);
  assert.equal(cache.add("a"), true);
  assert.equal(cache.add("a"), false);
  assert.equal(cache.add("b"), true);
  assert.equal(cache.add("c"), true);
  assert.equal(cache.add("a"), true);
});

test("text help rejects groups, outsiders, stale messages and images", async () => {
  const { shouldHandleText } = await import("./inbound.mjs");
  const text = baseMsg({ message: { conversation: "stock Maggi" } });
  assert.equal(shouldHandleText(text, ALLOWED, NOW).ok, true);
  assert.equal(shouldHandleText(baseMsg(), ALLOWED, NOW).ok, false);
  assert.equal(shouldHandleText({ ...text, key: { ...text.key, remoteJid: "1@g.us" } }, ALLOWED, NOW).ok, false);
  assert.equal(shouldHandleText({ ...text, key: { ...text.key, remoteJid: "919900000099@s.whatsapp.net" } }, ALLOWED, NOW).ok, false);
  assert.equal(shouldHandleText({ ...text, messageTimestamp: 1 }, ALLOWED, NOW).ok, false);
});

test("isWriteCommand routes action commands away from help", async () => {
  const { isWriteCommand } = await import("./inbound.mjs");
  assert.equal(isWriteCommand("ADD 20 Maggi 70g MRP 14 cost 11 batch B1 exp 2027-06-30"), true);
  assert.equal(isWriteCommand("CONFIRM WA123ABC"), true);
  assert.equal(isWriteCommand("CONFIRN"), true);
  assert.equal(isWriteCommand("cnfrm WA123ABC"), true);
  assert.equal(isWriteCommand("confirm karo"), true);
  assert.equal(isWriteCommand("cancle WA123ABC"), true);
  assert.equal(isWriteCommand("yes"), true);
  assert.equal(isWriteCommand("EDIT WA123ABC 1 qty 18"), true);
  assert.equal(isWriteCommand("CANCEL WA123ABC"), true);
  assert.equal(isWriteCommand("HISTORY"), true);
  assert.equal(isWriteCommand("How do I add stock?"), false);
  assert.equal(isWriteCommand("stock Maggi"), false);
  assert.equal(isWriteCommand("bill photo kaise bheju?"), false);
});

test("unsupported files and long text get help, and media captions never become stock commands", async () => {
  const { shouldHandleText, unsupportedReply } = await import("./inbound.mjs");
  for (const message of [{ audioMessage: {} }, { documentMessage: { caption: "ADD" } },
                         { videoMessage: {} }, { conversation: "x".repeat(1001) }]) {
    assert.equal(shouldHandleText(baseMsg({ message }), ALLOWED, NOW).ok, false);
    assert.ok(unsupportedReply(message));
  }
  assert.equal(shouldHandleText(
    baseMsg({ message: { imageMessage: { caption: "confirm" } } }), ALLOWED, NOW,
  ).ok, false);
});

test("only a phone-number direct chat or a resolved LID can pass the allow list", () => {
  const allowedPn = `${[...ALLOWED][0]}@s.whatsapp.net`;
  for (const remoteJid of ["1@newsletter", "1@broadcast", "1@g.us"]) {
    const key = { id: "m1", remoteJid, participantAlt: allowedPn };
    assert.equal(shouldHandleInbound(baseMsg({ key }), ALLOWED, NOW).ok, false);
  }
  const key = { id: "m1", remoteJid: "1@s.whatsapp.net", remoteJidAlt: allowedPn };
  assert.equal(shouldHandleInbound(baseMsg({ key }), ALLOWED, NOW).ok, false);
});

test("bridge gives bounded, safe replies for failed or malformed backend responses", async () => {
  const { requestInboundReply, INBOUND_UNAVAILABLE, withDeadline } = await import("./inbound.mjs");
  const call = (send) => requestInboundReply("http://example.invalid", "", {}, 100, send);
  for (const status of [429, 500, 503]) {
    assert.equal(await call(async () => new Response("private", { status })), INBOUND_UNAVAILABLE);
  }
  assert.equal(await call(async () => new Response("not JSON")), INBOUND_UNAVAILABLE);
  assert.equal(await call(async () => Response.json(null)), INBOUND_UNAVAILABLE);
  assert.equal(await call(async () => Response.json({ duplicate: true })), "");
  assert.equal((await call(async () => Response.json({ reply_text: "x".repeat(2000) }))).length, 1500);
  await assert.rejects(withDeadline(() => new Promise(() => {}), 5), /send_timeout/);
});
