import { test } from "node:test";
import assert from "node:assert/strict";
import { MemoryStore } from "../lib/repo.js";
import { getSeries, hideSeries, listSeries, reportSeries, saveSeries, useRepoStoreForTests } from "../lib/store.js";
import { sanitizeSeries, seriesSummary, seriesTexts } from "../lib/series.js";
import { ProgramError } from "../lib/program.js";

const step = { speedKph: 8, inclinePercent: 1, durationSeconds: 600 };
const raw = {
  name: " Lake runs\u0007 ",
  detail: "Three loops",
  kind: "RUNNING",
  level: "NOPE",
  country: "",
  workouts: [
    { title: "North loop", note: "Flat", kind: "Easy run", videoId: "Zs7Lzv2aawY", steps: [step] },
    { title: "South loop", videoId: "bad video!", place: { name: "Como", country: "Italy", alsoKnownAs: ["Lake Como", 5] }, steps: [{ speedKph: 40, inclinePercent: 30, durationSeconds: 300 }] },
  ],
};

test("a series is cleaned up: text trimmed, unknown values defaulted, steps held to the limits", () => {
  const s = sanitizeSeries(raw);
  assert.equal(s.name, "Lake runs");
  assert.equal(s.kind, "RUNNING");
  assert.equal(s.level, "BEGINNER");
  assert.equal(s.country, null);
  assert.equal(s.workouts[0].videoId, "Zs7Lzv2aawY");
  assert.equal(s.workouts[1].videoId, null);
  assert.equal(s.workouts[1].kind, "Workout");
  assert.deepEqual(s.workouts[1].place, { name: "Como", country: "Italy", note: "", alsoKnownAs: ["Lake Como"], style: "walking tour" });
  assert.equal(s.workouts[1].steps[0].speedKph, 12);
  assert.equal(s.workouts[1].steps[0].inclinePercent, 10);
  assert.ok(seriesTexts(s).includes("North loop"));
  const sum = seriesSummary("abcd", 1, s);
  assert.equal(sum.workouts, 2);
  assert.equal(sum.minutes, 15);
  assert.equal(sum.videoId, "Zs7Lzv2aawY");
});

test("broken series are refused", () => {
  assert.throws(() => sanitizeSeries(null), ProgramError);
  assert.throws(() => sanitizeSeries({ name: "x", workouts: [] }), ProgramError);
  assert.throws(() => sanitizeSeries({ workouts: [{ title: "a", steps: [step] }] }), ProgramError);
  assert.throws(() => sanitizeSeries({ name: "x", workouts: [{ title: "a", steps: [] }] }), ProgramError);
  assert.throws(() => sanitizeSeries({ name: "x", workouts: Array.from({ length: 61 }, (_, i) => ({ title: `w${i}`, steps: [step] })) }), ProgramError);
});

test("shared series are kept in the repository, listed newest first, and hidden after reports", async () => {
  useRepoStoreForTests(new MemoryStore());
  const s = sanitizeSeries(raw);
  await saveSeries({ id: "aaaa", series: s, createdAt: 1 });
  await saveSeries({ id: "bbbb", series: { ...s, name: "Second" }, createdAt: 2 });
  assert.deepEqual((await listSeries(0, 10)).map((x) => x.id), ["bbbb", "aaaa"]);
  assert.equal((await getSeries("aaaa"))?.series.name, "Lake runs");
  assert.equal(await reportSeries("aaaa", "v1", "spam"), 1);
  assert.equal(await reportSeries("aaaa", "v1", "spam"), 1); // the same person again
  assert.equal(await reportSeries("aaaa", "v2", "spam"), 2);
  await hideSeries("aaaa", "reported by 3 people");
  assert.equal(await getSeries("aaaa"), null);
  assert.ok(await getSeries("aaaa", true));
  assert.deepEqual((await listSeries(0, 10)).map((x) => x.id), ["bbbb"]);
  assert.equal(await reportSeries("nope", "v1", "spam"), null);
  useRepoStoreForTests(null);
});
