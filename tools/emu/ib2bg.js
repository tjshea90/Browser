// IB2 lab only (see ib2probe.js): passes the probe's messages to the lab server.
browser.runtime.onMessage.addListener(function (m, s) {
  if (!m || m.k !== 'ib2') return undefined;
  m.priv = !!(s && s.tab && s.tab.incognito); m.tab = s && s.tab ? s.tab.id : -1;
  fetch('http://localhost:8089/probe', { method: 'POST', body: JSON.stringify(m) }).catch(function () {});
  return undefined;
});
