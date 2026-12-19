# WhatsApp bridge (p67)

Sends Stockbridge's WhatsApp messages from **one linked phone number**, the way WhatsApp Web links. The server calls it; nothing else does.

**Read this first.** It uses an unofficial library (Baileys), which is against WhatsApp's terms. WhatsApp can ban the number. Use a **spare SIM** with WhatsApp on it, never anyone's main number. The bridge only ever writes to the numbers you list in `ALLOW_TO`, at most one message every 2 seconds.

## What it sends

- **Agent questions** ("Can you take 6 packs of …?") to the shop owner, with the server's `WHATSAPP_ASK_ALL=true`. Without it, only owners who usually answer on WhatsApp, or who haven't answered for hours, get them (as before, but now for real).
- **A copy of each order** a shop sends, to the distributor's order desk (`WHATSAPP_ORDER_TO`).

If the bridge is down, the phone is unlinked or a number isn't allowed, the message is dropped and logged. The app works exactly as before.

## Run it (on the laptop, about 5 minutes)

1. Install Node 20 or newer, then in this folder: `npm ci`
2. Start it:
   ```
   BRIDGE_TOKEN=<any random 32 characters> ALLOW_TO=<team numbers, comma-separated> npm start
   ```
3. A QR appears in the terminal. On the spare phone: WhatsApp > Settings > Linked devices > Link a device, and scan it. The terminal says "WhatsApp linked". The link is kept in `./auth`, so later starts need no QR.
4. The server must reach the bridge. With the server on Azure, open a tunnel from the laptop: `cloudflared tunnel --url http://localhost:8787`, and use the https address it prints.
5. On the server (Azure app settings), set:
   - `WHATSAPP_BRIDGE_URL` = the tunnel address
   - `WHATSAPP_BRIDGE_TOKEN` = the same token as step 2
   - `WHATSAPP_ASK_ALL` = `true` for the demo
   - `WHATSAPP_DEMO_TO` = the team phone that should receive the owners' messages (the seeded owners' phones aren't real WhatsApp numbers)
   - `WHATSAPP_ORDER_TO` = the team phone playing the distributor's order desk
   Every number used here must also be in `ALLOW_TO`. Restart the server.
6. Check: `curl localhost:8787/status` says `linked`.

Leave the terminal open during the demo: the bridge stops when it closes. To turn WhatsApp off, clear `WHATSAPP_BRIDGE_URL` and restart the server.

## Tests

`npm test` checks the allow list, number format and pacing. The server side is tested in `backend/tests/test_whatsapp_bridge.py` and `test_messages_api.py`.
