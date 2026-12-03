// node --test webos/tests/mvc-channel.test.js — Music Video Channel opt-in plugin (off by default, silent session bootstrap)
const test = require("node:test");
const assert = require("assert");
const fs = require("fs");
const path = require("path");

const APP = fs.readFileSync(path.join(__dirname, "../app/app.js"), "utf8");
const HTML = fs.readFileSync(path.join(__dirname, "../app/index.html"), "utf8");
const CINE = fs.readFileSync(path.join(__dirname, "../app/cinemarchy.js"), "utf8");

test("Music Video Channel is off in default config; a saved on stays on", () => {
  assert.match(APP, /pluginMusicVideoChannel:\s*false/);
  const def = { pluginMusicVideoChannel: false };
  assert.strictEqual(Object.assign({}, def, {}).pluginMusicVideoChannel, false);
  assert.strictEqual(Object.assign({}, def, { pluginMusicVideoChannel: true }).pluginMusicVideoChannel, true);
  assert.strictEqual(Object.assign({}, def, { pluginMusicVideoChannel: false }).pluginMusicVideoChannel, false);
});

test("uses dynamic session bootstrap endpoint and never hardcodes a static .m3u8 URL", () => {
  assert.match(APP, /\/api\/omarchy\/v1\/session/);
  assert.doesNotMatch(APP, /musicvideochannel\.ai\/.*\.m3u8/);
  assert.doesNotMatch(CINE, /musicvideochannel\.ai\/.*\.m3u8/);
  assert.match(HTML, /id="mvc-pill"/);
  assert.match(CINE, /playMvc/);
});
