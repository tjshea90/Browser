/* ACC1 (owner 2026-12-27, several accounts of one site): starts jar1.sys.mjs, which says what it does and why. Runs in the engine's parent process when this extension starts: only at the first download from an added account
 * (net/AccountJar.kt), which switches the extension off again at once; what it started stays until the process ends. */
'use strict';
/* globals ExtensionAPI, ChromeUtils */
this.kestrelJar = class extends ExtensionAPI {
  onStartup() { ChromeUtils.importESModule('resource://android/assets/kestrel-jar/jar1.sys.mjs').start(); }   // the engine keeps compiled modules by name: a changed file needs a new name (jar2 ...) and a new version in manifest.json
  getAPI() { return { kestrelJar: {} }; }
};
