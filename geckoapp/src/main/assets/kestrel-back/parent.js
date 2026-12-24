/* IB2 (owner message 2026-12-24T05:45Z): registers the page actor (child1.sys.mjs says what it does and why). Runs in the engine's parent process when this extension starts; switching the extension off takes the actor away. */
'use strict';
/* globals ExtensionAPI, ChromeUtils */
this.kestrelBack = class extends ExtensionAPI {
  onStartup() {
    if (this.on) return;
    ChromeUtils.registerWindowActor('KestrelBack', {
      messageManagerGroups: ['browsers'],
      matches: ['http://*/*', 'https://*/*'],
      child: {
        esModuleURI: this.extension.rootURI.resolve('child1.sys.mjs'),   // the engine keeps compiled modules by name: a changed file needs a new name (child2...) and a new version in manifest.json
        events: { beforeunload: { capture: true, mozSystemGroup: true } },
      },
    });
    this.on = true;
  }
  onShutdown() {
    if (!this.on) return;
    this.on = false;
    ChromeUtils.unregisterWindowActor('KestrelBack');
  }
  getAPI() { return { kestrelBack: {} }; }
};
