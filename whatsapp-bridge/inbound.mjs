// Pure helpers for opt-in inbound WhatsApp bill-photo intake (p82).
import { normalise } from "./rules.mjs";

export const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
const MAX_AGE_MS = 120_000;

/** Extract sender phone digits from a Baileys message key, preferring PN alt JID when remoteJid is a LID. */
export function senderPhoneFromKey(key) {
  const jid = key?.remoteJid;
  const candidates = typeof jid === "string" && jid.endsWith("@lid")
    ? [key.remoteJidAlt, key.participantAlt] : [jid];
  for (const candidate of candidates) {
    if (typeof candidate !== "string" || !candidate.endsWith("@s.whatsapp.net")) continue;
    const [raw] = candidate.split(/[:@]/);
    if (/^\d+$/.test(raw)) {
      const digits = normalise(raw);
      if (digits) return digits;
    }
  }
  return null;
}

/** Extract basic image info from a Baileys message object, or null when not an image message. */
export function extractImageInfo(message) {
  const img = message?.imageMessage ?? message?.ephemeralMessage?.message?.imageMessage
    ?? message?.viewOnceMessage?.message?.imageMessage;
  if (!img) return null;
  const mime = String(img.mimetype ?? "image/jpeg").split(";")[0].trim().toLowerCase();
  if (!["image/jpeg", "image/png", "image/webp"].includes(mime)) return null;
  const fileLength = Number(img.fileLength ?? 0);
  if (fileLength > MAX_IMAGE_BYTES) return null;
  return { mime, fileLength };
}

/** Decide whether an inbound WhatsApp upsert message should be forwarded to the backend draft endpoint. */
export function shouldHandleInbound(msg, allowed, nowMs = Date.now()) {
  if (!msg?.key?.id) return { ok: false, reason: "no_id" };
  if (msg.key.fromMe) return { ok: false, reason: "from_me" };
  const jid = String(msg.key.remoteJid ?? "");
  if (!jid.endsWith("@s.whatsapp.net") && !jid.endsWith("@lid")) return { ok: false, reason: "group_or_broadcast" };
  const tsMs = Number(msg.messageTimestamp ?? 0) * 1000;
  if (!Number.isFinite(tsMs) || !tsMs || Math.abs(nowMs - tsMs) > MAX_AGE_MS) return { ok: false, reason: "stale" };
  const sender = senderPhoneFromKey(msg.key);
  if (!sender || !allowed.has(sender)) return { ok: false, reason: "sender_not_allowed" };
  const image = extractImageInfo(msg.message);
  const address = { id: msg.key.id, sender, replyJid: jid };
  if (!image) return { ok: false, reason: "not_image", ...address };
  return { ok: true, ...address, image };
}

/** Bounded in-memory message-ID deduplicator. */
export function createDedupeCache(maxSize = 500) {
  const order = [];
  const seen = new Set();
  return {
    add(id) {
      if (seen.has(id)) return false;
      seen.add(id);
      order.push(id);
      while (order.length > maxSize) {
        const old = order.shift();
        seen.delete(old);
      }
      return true;
    },
  };
}

const WRITE_CMD_RE = /^\s*(?:add(?:\s+stock)?\b|stock\s+add\b|receive\b|restock\b|inward\b|confirm\b|confirn\b|comfirm\b|confrim\b|confrm\b|cnfrm\b|save\b|done\b|yes\b|haan\b|ha\b|ok\b|edit\b|cancel\b|cancle\b|cncl\b|no\b|nahi\b|nahin\b|stop\b|reject\b|mat\b|history\b|log\b|activity\b|recent\b)/i;

/** True when an inbound text message should go to the autonomous write endpoint instead of help. */
export function isWriteCommand(text) {
  return typeof text === "string" && WRITE_CMD_RE.test(text.trim());
}

export function shouldHandleText(msg, allowed, nowMs = Date.now()) {
  const checked = shouldHandleInbound(msg, allowed, nowMs);
  if (checked.reason !== "not_image") return { ok: false };
  const text = msg.message?.conversation ?? msg.message?.extendedTextMessage?.text;
  if (typeof text !== "string" || !text.trim() || text.length > 1000) return { ok: false };
  return { ...checked, ok: true, text: text.trim() };
}

export function unsupportedReply(message) {
  const content = message?.ephemeralMessage?.message ?? message;
  if (content?.audioMessage || content?.documentMessage || content?.videoMessage || content?.imageMessage) {
    return "Please send the bill as a clear photo under 5 MB, or type the stock details.";
  }
  const text = content?.conversation ?? content?.extendedTextMessage?.text;
  if (typeof text === "string" && text.length > 1000) {
    return "Please send a shorter message with the item and stock details.";
  }
  return "";
}

export const INBOUND_UNAVAILABLE =
  "I couldn't get a reply from Stockbridge. Check HISTORY before trying a stock change again.";

export async function requestInboundReply(url, token, payload, timeout, send = fetch) {
  try {
    const response = await send(url, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify(payload),
      signal: AbortSignal.timeout(timeout),
    });
    if (!response.ok) return INBOUND_UNAVAILABLE;
    const result = await response.json();
    if (result?.duplicate === true) return "";
    return typeof result?.reply_text === "string" && result.reply_text.trim()
      ? result.reply_text.slice(0, 1500) : INBOUND_UNAVAILABLE;
  } catch {
    return INBOUND_UNAVAILABLE;
  }
}

export async function withDeadline(send, timeout = 10_000) {
  let timer;
  try {
    return await Promise.race([
      send(),
      new Promise((_, reject) => { timer = setTimeout(() => reject(new Error("send_timeout")), timeout); }),
    ]);
  } finally {
    clearTimeout(timer);
  }
}
