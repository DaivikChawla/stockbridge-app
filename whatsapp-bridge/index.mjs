// Stockbridge WhatsApp bridge: sends the server's WhatsApp messages from one linked phone number.
//
// It links like WhatsApp Web: run it, scan the QR from WhatsApp on the phone (Linked devices), and it stays
// linked (the session is kept in ./auth). The server calls POST /send; nothing else talks to it.
//
// This uses an unofficial library, which is against WhatsApp's terms and can get the number banned. Use a spare SIM,
// never anyone's main number. It only ever writes to the numbers on ALLOW_TO, at most one message every 2 s.
//
// Env: BRIDGE_TOKEN (required, the same value as the server's WHATSAPP_BRIDGE_TOKEN), ALLOW_TO (comma-separated
// numbers it may write to), PORT (default 8787), HOST (default 127.0.0.1), AUTH_DIR (default ./auth).
import { createHash, timingSafeEqual } from "node:crypto";
import http from "node:http";

import makeWASocket, { DisconnectReason, downloadMediaMessage, useMultiFileAuthState } from "@whiskeysockets/baileys";
import qrcode from "qrcode-terminal";

import {
  createDedupeCache, INBOUND_UNAVAILABLE, MAX_IMAGE_BYTES, requestInboundReply,
  withDeadline, shouldHandleInbound, shouldHandleText, unsupportedReply,
} from "./inbound.mjs";
import { allowList, makePacer, normalise, refuse } from "./rules.mjs";

const PORT = Number(process.env.PORT ?? 8787);
const TOKEN = process.env.BRIDGE_TOKEN ?? "";
const ALLOWED = allowList(process.env.ALLOW_TO);
const AUTH_DIR = process.env.AUTH_DIR ?? "./auth";
const HOST = process.env.HOST ?? "127.0.0.1"; // 0.0.0.0 only behind a tunnel or firewall: the token is the only lock
const INBOUND_ENABLED = String(process.env.INBOUND_ENABLED ?? "false").toLowerCase() === "true";
const HELP_ENABLED = String(process.env.HELP_ENABLED ?? "false").toLowerCase() === "true";
const WRITE_ENABLED = String(process.env.WRITE_ENABLED ?? "false").toLowerCase() === "true";
const BACKEND_API_URL = String(process.env.BACKEND_API_URL ?? "").replace(/\/+$/, "");
const MAX_SEND_WAIT_MS = 10_000;
const pace = makePacer(2000);
const seenInbound = createDedupeCache(500);
const quiet = { level: "silent", child: () => quiet, trace() {}, debug() {}, info() {}, warn() {}, error() {}, fatal() {} };

if (TOKEN.length < 16) {
  console.error("Set BRIDGE_TOKEN to a random string of at least 16 characters (the server sends the same one).");
  process.exit(1);
}
if (ALLOWED.size === 0) console.warn("ALLOW_TO is empty: every send will be refused until you list the team's numbers.");

let sock = null;
let state = "starting";

async function connect() {
  const { state: auth, saveCreds } = await useMultiFileAuthState(AUTH_DIR);
  sock = makeWASocket({ auth, logger: quiet, printQRInTerminal: false });
  sock.ev.on("creds.update", saveCreds);
  sock.ev.on("connection.update", ({ connection, lastDisconnect, qr }) => {
    if (qr) {
      state = "waiting_for_qr";
      console.log("Scan this from WhatsApp on the bridge phone: Settings > Linked devices > Link a device");
      qrcode.generate(qr, { small: true });
    }
    if (connection === "open") {
      state = "linked";
      console.log("WhatsApp linked. Ready to send.");
    }
    if (connection === "close") {
      const code = lastDisconnect?.error?.output?.statusCode;
      if (code === DisconnectReason.loggedOut) {
        state = "logged_out";
        console.error("The phone unlinked this bridge. Delete the auth folder and run it again to scan a new QR.");
        return;
      }
      state = "reconnecting";
      setTimeout(() => connect().catch(() => console.error("reconnect failed")), 3000);
    }
  });
  if ((INBOUND_ENABLED || HELP_ENABLED || WRITE_ENABLED) && BACKEND_API_URL) {
    sock.ev.on("messages.upsert", async ({ messages, type }) => {
      if (type !== "notify" || state !== "linked") return;
      for (const msg of messages ?? []) {
        const address = shouldHandleInbound(msg, ALLOWED);
        if (!address.sender) continue;
        const text = (HELP_ENABLED || WRITE_ENABLED) && shouldHandleText(msg, ALLOWED).text;
        const fallback = !text && !address.ok ? unsupportedReply(msg.message) : "";
        if (!(text || fallback || (address.ok && INBOUND_ENABLED))) continue;
        if (!seenInbound.add(`${address.sender}:${address.id}`)) continue;

        let replyText = fallback;
        const metadata = { message_id: address.id, sender_phone: address.sender };
        if (text) {
          const path = WRITE_ENABLED ? "action" : "help";
          replyText = await requestInboundReply(
            `${BACKEND_API_URL}/v1/inbound/whatsapp/${path}`, TOKEN,
            { ...metadata, text: WRITE_ENABLED ? text : text.slice(0, 500) }, WRITE_ENABLED ? 20_000 : 12_000,
          );
        } else if (address.ok && INBOUND_ENABLED) {
          try {
            const buf = await withDeadline(() => downloadMediaMessage(
              msg, "buffer", {}, { logger: quiet, reuploadRequest: sock.updateMediaMessage },
            ));
            if (Buffer.isBuffer(buf) && buf.length > 0 && buf.length <= MAX_IMAGE_BYTES) {
              replyText = await requestInboundReply(
                `${BACKEND_API_URL}/v1/inbound/whatsapp/bill`, TOKEN,
                { ...metadata, image_base64: buf.toString("base64"), mime_type: address.image.mime }, 30_000,
              );
            } else {
              replyText = unsupportedReply({ imageMessage: {} });
            }
          } catch {
            replyText = INBOUND_UNAVAILABLE;
          }
        }
        if (!replyText) continue;
        const wait = pace(MAX_SEND_WAIT_MS);
        if (wait === null) continue;
        await new Promise((resolve) => setTimeout(resolve, wait));
        try {
          await withDeadline(() => sock.sendMessage(address.replyJid, { text: replyText }));
        } catch {
          console.warn("inbound reply could not be sent");
        }
      }
    });
  }
}

function reply(res, code, body) {
  res.writeHead(code, { "content-type": "application/json" });
  res.end(JSON.stringify(body));
}

// Compares hashes, so the check takes the same time however much of a wrong token matches.
const WANT = createHash("sha256").update(`Bearer ${TOKEN}`).digest();
function sameToken(header) {
  return timingSafeEqual(createHash("sha256").update(String(header ?? "")).digest(), WANT);
}

const server = http.createServer((req, res) => {
  if (req.method === "GET" && req.url === "/status") return reply(res, 200, { state });
  if (req.method !== "POST" || req.url !== "/send") return reply(res, 404, { error: "not_found" });
  if (!sameToken(req.headers.authorization)) return reply(res, 401, { error: "unauthorized" });
  let raw = "";
  req.on("data", (c) => {
    raw += c;
    if (raw.length > 10_000) req.destroy();
  });
  req.on("end", async () => {
    let body;
    try {
      body = JSON.parse(raw);
    } catch {
      return reply(res, 400, { error: "bad_json" });
    }
    const why = refuse(body, ALLOWED);
    if (why) return reply(res, 422, { error: why });
    if (state !== "linked" || !sock) return reply(res, 503, { error: "not_linked", state });
    const wait = pace(MAX_SEND_WAIT_MS);
    if (wait === null) return reply(res, 429, { error: "too_many" });
    await new Promise((r) => setTimeout(r, wait));
    try {
      const sent = await withDeadline(() => sock.sendMessage(`${normalise(body.to)}@s.whatsapp.net`, { text: body.text }));
      console.log(`sent ${body.text.length} chars`); // never the number or the text
      reply(res, 200, { id: sent?.key?.id ?? null });
    } catch {
      // The error's text can carry the number it was sending to: reply and log its kind only.
      console.error("send failed");
      reply(res, 502, { error: "send_failed" });
    }
  });
});

server.listen(PORT, HOST, () => console.log(`Bridge on http://${HOST}:${PORT}`));
connect().catch(() => {
  console.error("could not start");
  process.exit(1);
});
