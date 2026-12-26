/* IB2 (owner message 2026-12-24T05:45Z): registers the page actor (child2.sys.mjs says what it does and why, parent2.sys.mjs is its other half). Runs in the engine's parent process when this extension starts.
 * An extension that is on costs about 0.1 s of every start of the engine (measured, research/IB2_INSTANT_BACK_TWO_PAGES_2026-12-24.md), so the app starts this one only after the first page and switches it off again at
 * once (InstantBack.kt): the actor stays until the process ends, and the next start of the engine does not see the extension. */
'use strict';
/* globals ExtensionAPI, ChromeUtils, Services */
const HERE = 'resource://android/assets/kestrel-back/';               // not extension.rootURI: that is the jar:file: address of the APK, and the engine takes modules only from its own schemes (resource:, chrome:, moz-src:)
this.kestrelBack = class extends ExtensionAPI {
  onStartup() {
    try {
      ChromeUtils.registerWindowActor('KestrelBack', {
        messageManagerGroups: ['browsers'],
        matches: ['http://*/*', 'https://*/*'],
        safeForUntrustedWebProcess: true,                               // it may run in the process of web pages: the only thing the page's side can ask of the parent half is "hold the next page for at most 150 ms"
        // the engine keeps compiled modules by name: a changed file needs a new name (child2, parent2 ...) and a new version in manifest.json
        parent: { esModuleURI: HERE + 'parent2.sys.mjs' },
        child: {
          esModuleURI: HERE + 'child2.sys.mjs',
          events: {                                                     // the system group: after the page's own listeners; the click before them, because they may leave the page at once
            DOMContentLoaded: { capture: true, mozSystemGroup: true }, beforeunload: { capture: true, mozSystemGroup: true }, click: { capture: true, wantUntrusted: true },
          },
        },
      });
    } catch (e) {
      if (e.name !== 'NotSupportedError') throw e;                      // this process already has it
    }
    Services.prefs.getDefaultBranch('').setBoolPref('kestrel.back.registered', true);   // the proof the app asks for (an extension that fails to start says so to nobody); on the default branch: gone with the process
  }
  getAPI() { return { kestrelBack: {} }; }
};
