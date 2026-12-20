import assert from "node:assert/strict";
import { test } from "node:test";

import { allowList, makePacer, normalise, refuse } from "./rules.mjs";

test("phone numbers are normalised to digits with the country code", () => {
  assert.equal(normalise("+91 98765 43210"), "919876543210");
  assert.equal(normalise("9876543210"), "919876543210");
  assert.equal(normalise("12345"), null);
  assert.equal(normalise(undefined), null);
});

test("only numbers on the allow list are written to", () => {
  const allowed = allowList("+919876543210, 9123456789");
  assert.equal(refuse({ to: "+91 98765 43210", text: "hi" }, allowed), null);
  assert.equal(refuse({ to: "919999999999", text: "hi" }, allowed), "number_not_allowed");
  assert.equal(refuse({ to: "abc", text: "hi" }, allowed), "not_a_phone_number");
  assert.equal(refuse({ to: "9123456789", text: "  " }, allowed), "empty_text");
  assert.equal(refuse({ to: "9123456789", text: "x".repeat(1501) }, allowed), "text_too_long");
  assert.equal(allowList("").size, 0);
});

test("messages are paced", () => {
  let t = 1000;
  const pace = makePacer(2000, () => t);
  assert.equal(pace(), 0);
  assert.equal(pace(), 2000);
  t = 5000;
  assert.equal(pace(), 0);
});

test("a rejected message leaves the next available slot unchanged", () => {
  let t = 1000;
  const pace = makePacer(2000, () => t);
  assert.equal(pace(2000), 0);
  assert.equal(pace(2000), 2000);
  assert.equal(pace(2000), null);
  t += 2000;
  assert.equal(pace(2000), 2000);
});

test("refuses null and non-object JSON payloads", () => {
  for (const body of [null, [], "text"]) assert.equal(refuse(body, new Set()), "bad_payload");
});
