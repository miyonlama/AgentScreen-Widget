import assert from "node:assert/strict";
import test from "node:test";
import vm from "node:vm";
import { existsSync, readFileSync, statSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";

const fixtureDir = dirname(fileURLToPath(import.meta.url));
const htmlPath = join(fixtureDir, "widget.html");
const dataPath = join(fixtureDir, "data.json");
const expectedKeys = ["title", "artist", "badge", "elapsed", "remaining", "progress"];

function readFixture() {
  assert.ok(existsSync(htmlPath), "widget.html fixture exists");
  assert.ok(existsSync(dataPath), "data.json fixture exists");
  const html = readFileSync(htmlPath, "utf8");
  const data = JSON.parse(readFileSync(dataPath, "utf8"));
  const scripts = [...html.matchAll(/<script[^>]*>([\s\S]*?)<\/script>/gi)];
  assert.ok(scripts.length, "widget has a runnable inline script");
  return { html, data, script: scripts.at(-1)[1] };
}

function render(script, agentData) {
  const elements = Object.fromEntries([
    ...expectedKeys.filter((key) => key !== "progress"),
    "progress-fill",
  ].map((id) => {
    const element = { textContent: "", style: {} };
    Object.defineProperty(element, "innerHTML", {
      get: () => "",
      set: () => { throw new Error("widget must not insert data as HTML"); },
    });
    return [id, element];
  }));
  vm.runInNewContext(script, {
    window: { agentData },
    document: { getElementById: (id) => elements[id] ?? null },
  }, { timeout: 1000 });
  return elements;
}

test("fixture data is flat strings and every local asset is packaged", () => {
  const { html, data } = readFixture();
  assert.deepEqual(Object.keys(data).sort(), [...expectedKeys].sort());
  assert.ok(Object.values(data).every((value) => typeof value === "string"));
  for (const path of ["assets/qa-spotify-cover.png", "assets/qa-spotify-font.ttf", "assets/OFL.txt"]) {
    const file = join(fixtureDir, path);
    assert.ok(existsSync(file), path + " is packaged");
    assert.ok(statSync(file).size > 0, path + " is nonempty");
  }
  assert.doesNotMatch(html, /https?:\/\//i, "fixture does not request remote resources");
  const resources = [
    ...[...html.matchAll(/\b(?:src|href)=["']([^"']+)["']/gi)].map((match) => match[1]),
    ...[...html.matchAll(/url\(["']?([^"')]+)["']?\)/gi)].map((match) => match[1]),
  ];
  for (const resource of resources) {
    assert.ok(existsSync(join(fixtureDir, resource)), resource + " resolves locally");
  }
  const cover = readFileSync(join(fixtureDir, "assets/qa-spotify-cover.png"));
  const width = cover.readUInt32BE(16);
  const height = cover.readUInt32BE(20);
  assert.equal(width * 4, height * 3, "cover uses a 3:4 book-jacket ratio");
  assert.match(html, /id="badge"/);
  assert.match(html, /id="elapsed"/);
  assert.match(html, /id="remaining"/);
  assert.equal([...html.matchAll(/class="dot"/g)].length, 5, "five static dots are present");
  assert.doesNotMatch(html, /<button|onclick=/i, "fixture has no active controls");
});

test("renders fixture metadata as text and clamps progress", () => {
  const { script, data } = readFixture();
  const hostile = {
    ...data,
    title: "<img src=x>",
    artist: "<script>alert(1)</script>",
    badge: "<b>8d</b>",
    elapsed: "<i>44p</i>",
    remaining: "<svg>",
    progress: "41",
  };
  const elements = render(script, hostile);
  for (const key of expectedKeys.filter((key) => key !== "progress")) {
    assert.equal(elements[key].textContent, hostile[key]);
  }
  assert.equal(elements["progress-fill"].style.width, "41%");
});

test("missing metadata uses safe defaults", () => {
  const { script } = readFixture();
  const elements = render(script, {});
  assert.equal(elements.title.textContent, "Untitled recording");
  assert.equal(elements.artist.textContent, "Unknown artist");
  assert.equal(elements.badge.textContent, "8d");
  assert.equal(elements.elapsed.textContent, "0p");
  assert.equal(elements.remaining.textContent, "−0p");
  assert.equal(elements["progress-fill"].style.width, "0%");
});

test("invalid and out-of-range progress stays between zero and one hundred", () => {
  const { script } = readFixture();
  for (const [progress, expected] of [["bad", "0%"], ["-4", "0%"], ["125", "100%"]]) {
    assert.equal(render(script, { progress })["progress-fill"].style.width, expected);
  }
});
