import assert from "node:assert/strict";
import test from "node:test";
import vm from "node:vm";
import { existsSync, readFileSync } from "node:fs";

const root = new URL("./", import.meta.url);
function fixture(name) {
  const directory = new URL(`${name}/`, root);
  assert.ok(existsSync(new URL("widget.html", directory)), `${name} HTML exists`);
  assert.ok(existsSync(new URL("data.json", directory)), `${name} data exists`);
  return {
    directory,
    html: readFileSync(new URL("widget.html", directory), "utf8"),
    data: JSON.parse(readFileSync(new URL("data.json", directory), "utf8")),
  };
}

for (const name of ["agenda", "lilies", "candles"]) {
  test(`${name} is portable, transparent, and uses a flat string map`, () => {
    const { directory, html, data } = fixture(name);
    assert.ok(data && !Array.isArray(data));
    assert.ok(Object.values(data).every(value => typeof value === "string"));
    assert.match(html, /name="viewport"/);
    assert.match(html, /background:\s*transparent/);
    assert.doesNotMatch(html, /(?:https?:|file:|content:)\/\//i);
    for (const match of html.matchAll(/\bsrc=["']([^"']+)["']/g)) {
      assert.ok(existsSync(new URL(match[1], directory)), `${name}: ${match[1]} exists`);
    }
    assert.doesNotMatch(html, /<button\b|onclick=/i);
  });
}

test("agenda renders supplied fields as text and labels sample content", () => {
  const { html, data } = fixture("agenda");
  assert.match(html, /Sample agenda/);
  const elements = Object.fromEntries(Object.keys(data).map(id => {
    const element = { textContent: "" };
    Object.defineProperty(element, "innerHTML", { set() { throw Error("Unsafe HTML insertion"); } });
    return [id, element];
  }));
  const script = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)].at(-1)?.[1];
  assert.ok(script, "agenda binds the agent data");
  const hostile = Object.fromEntries(Object.keys(data).map(key => [key, `<img src=x>${key}`]));
  for (const agentData of [hostile, undefined]) {
    vm.runInNewContext(script, {
      window: { agentData },
      document: { getElementById: id => elements[id] },
    }, { timeout: 1000 });
    for (const key of Object.keys(data)) {
      assert.equal(elements[key].textContent, agentData ? hostile[key] : data[key]);
    }
  }
});

test("wallpaper and square photo images have useful shipped dimensions", () => {
  for (const [path, minWidth, ratio] of [
    ["wallpaper.png", 720, 720 / 1600],
    ["lilies/assets/photo.png", 640, 1],
    ["candles/assets/photo.png", 640, 1],
  ]) {
    const file = new URL(path, root);
    assert.ok(existsSync(file), `${path} exists`);
    const png = readFileSync(file);
    assert.equal(png.subarray(1, 4).toString(), "PNG");
    assert.ok(png.readUInt32BE(16) >= minWidth);
    assert.equal(png.readUInt32BE(16) / png.readUInt32BE(20), ratio);
  }
});
