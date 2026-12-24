/* IB2 (owner message 2026-12-24T05:45Z): registers the page actor (child1.sys.mjs says what it does and why, parent1.sys.mjs is its other half). Runs in the engine's parent process when this extension starts; switching the extension off takes the actor away. */
'use strict';
/* globals ExtensionAPI, ChromeUtils */
this.kestrelBack = class extends ExtensionAPI {
  onStartup() {
    if (this.registered) return;                                        // not "on": every ExtensionAPI already has a method of that name
    ChromeUtils.registerWindowActor('KestrelBack', {
      messageManagerGroups: ['browsers'],
      matches: ['http://*/*', 'https://*/*'],
      safeForUntrustedWebProcess: true,                                 // it may run in the process of web pages: the only thing the page's side can ask of the parent half is "hold the next page for at most 150 ms"
      // the engine keeps compiled modules by name: a changed file needs a new name (child2, parent2 ...) and a new version in manifest.json
      parent: { esModuleURI: this.extension.rootURI.resolve('parent1.sys.mjs') },
      child: {
        esModuleURI: this.extension.rootURI.resolve('child1.sys.mjs'),
        events: { beforeunload: { capture: true, mozSystemGroup: true } },
      },
    });
    this.registered = true;
  }
  onShutdown() {
    if (!this.registered) return;
    this.registered = false;
    ChromeUtils.unregisterWindowActor('KestrelBack');
  }
  getAPI() { return { kestrelBack: {} }; }
};
