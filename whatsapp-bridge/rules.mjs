// Pure checks the bridge runs before it sends anything (tested in rules.test.mjs).

/** Digits only, with India's 91 added to a bare 10-digit mobile number. Null when it isn't a phone number. */
export function normalise(phone) {
  const d = String(phone ?? "").replace(/\D/g, "");
  if (d.length === 10) return `91${d}`;
  if (d.length >= 11 && d.length <= 15) return d;
  return null;
}

/** The comma-separated ALLOW_TO list as a set of normalised numbers. */
export function allowList(raw) {
  return new Set(String(raw ?? "").split(",").map(normalise).filter(Boolean));
}

/** Why a send must be refused, or null when it may go. The bridge only ever writes to numbers on ALLOW_TO. */
export function refuse(body, allowed) {
  if (!body || typeof body !== "object" || Array.isArray(body)) return "bad_payload";
  const { to, text } = body;
  const n = normalise(to);
  if (!n) return "not_a_phone_number";
  if (!allowed.has(n)) return "number_not_allowed";
  if (typeof text !== "string" || !text.trim()) return "empty_text";
  if (text.length > 1500) return "text_too_long";
  return null;
}

/** Reserve a send slot and return its delay, or return null if it exceeds the caller's wait limit. */
export function makePacer(gapMs, now = () => Date.now()) {
  let next = 0;
  return (maxWaitMs = Infinity) => {
    const t = now();
    const wait = Math.max(0, next - t);
    if (wait > maxWaitMs) return null;
    next = Math.max(t, next) + gapMs;
    return wait;
  };
}
