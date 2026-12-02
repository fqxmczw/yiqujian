const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { execFileSync } = require('node:child_process');
const { defineConfig } = require('@playwright/test');

const localChrome = 'C:/Program Files/Google/Chrome/Application/chrome.exe';
const launchOptions = fs.existsSync(localChrome) ? { executablePath: localChrome } : {};

// Playwright runner picks the port once; workers inherit it through this variable.
const HANDOFF = '_YIQJ_PW_PORT';
const PREFERRED_PORT = 4173;
const FALLBACK_PORTS = [14173, 24173, 34173];
// Ports Chromium refuses to navigate to (ERR_UNSAFE_PORT).
const UNSAFE_PORTS = new Set([1, 7, 9, 11, 13, 15, 17, 19, 20, 21, 22, 23, 25, 37, 42, 43, 53, 69, 77, 79, 87, 95, 101, 102, 103, 104, 109, 110, 111, 113, 115, 117, 119, 123, 135, 137, 139, 143, 161, 179, 389, 427, 465, 512, 513, 514, 515, 526, 530, 531, 532, 540, 548, 554, 556, 563, 587, 601, 636, 989, 990, 993, 995, 1719, 1720, 1723, 2049, 3659, 4045, 5060, 5061, 6000, 6566, 6665, 6666, 6667, 6668, 6669, 6697, 10080]);
// Everything the browser loads or the service worker precaches must match the workspace before an existing server is reused.
const REUSE_CHECK_FILES = ['index.html', 'styles.css', 'barcode.js', 'parser.js', 'app.js', 'manifest.webmanifest', 'sw.js',
  'assets/pickup-lockers.png', 'assets/app-icon.svg', 'assets/app-icon.png', 'assets/app-icon-512.png'];

function parsePort(raw, name) {
  const text = String(raw).trim();
  const port = Number(text);
  if (!/^\d+$/.test(text) || port < 1 || port > 65535) {
    throw new RangeError(`Invalid ${name}="${raw}": expected an integer between 1 and 65535.`);
  }
  if (UNSAFE_PORTS.has(port)) {
    throw new RangeError(`Invalid ${name}="${raw}": Chromium blocks this port (ERR_UNSAFE_PORT).`);
  }
  return port;
}

function workspaceHashes() {
  const hash = rel => crypto.createHash('sha256').update(fs.readFileSync(path.join(__dirname, rel))).digest('hex');
  // The service worker precaches both './' and './index.html', so both URLs are checked separately.
  const entries = REUSE_CHECK_FILES.map(rel => ({ urlPath: `/${rel}`, rel, sha256: hash(rel) }));
  entries.push({ urlPath: '/', rel: 'index.html (as /)', sha256: hash('index.html') });
  return entries;
}

// Runs in a child process so the config itself stays synchronous.
// Output: { port, reuse } or exits non-zero with a readable message (port + resource path).
function probe(explicitPort, allowReuse) {
  const script = `
    const net = require('node:net');
    const http = require('node:http');
    const crypto = require('node:crypto');
    const explicitPort = ${explicitPort === null ? 'null' : explicitPort};
    const allowReuse = ${allowReuse};
    const files = ${JSON.stringify(workspaceHashes())};
    const candidates = explicitPort !== null ? [explicitPort] : [${[PREFERRED_PORT, ...FALLBACK_PORTS].join(',')}];

    function fetchHash(port, urlPath) {
      return new Promise(resolve => {
        let settled = false;
        const done = value => { if (!settled) { settled = true; clearTimeout(timer); resolve(value); } };
        const req = http.get({ host: '127.0.0.1', port, path: urlPath }, res => {
          if (res.statusCode !== 200) { res.destroy(); return done({ error: 'HTTP ' + res.statusCode }); }
          const hash = crypto.createHash('sha256');
          res.on('data', chunk => hash.update(chunk));
          res.on('end', () => done({ sha256: hash.digest('hex') }));
          res.on('aborted', () => done({ error: 'connection aborted' }));
          res.on('error', () => done({ error: 'response error' }));
        });
        const timer = setTimeout(() => { req.destroy(); done({ error: 'timeout' }); }, 1500);
        req.on('error', () => done({ error: 'request error' }));
      });
    }

    async function mismatch(port) {
      for (const file of files) {
        const res = await fetchHash(port, file.urlPath);
        if (res.error) return file.rel + ' (' + res.error + ')';
        if (res.sha256 !== file.sha256) return file.rel + ' (content differs from workspace)';
      }
      return '';
    }

    function listening(host, port) {
      return new Promise(resolve => {
        const sock = net.connect({ host, port });
        sock.setTimeout(250);
        sock.once('connect', () => { sock.destroy(); resolve(true); });
        sock.once('timeout', () => { sock.destroy(); resolve(false); });
        sock.once('error', () => { sock.destroy(); resolve(false); });
      });
    }

    function bind(host, port) {
      return new Promise(resolve => {
        const srv = net.createServer();
        srv.once('error', err => resolve({ ok: false, code: err.code }));
        srv.listen({ port, host, exclusive: true }, () => { const p = srv.address().port; srv.close(() => resolve({ ok: true, port: p })); });
      });
    }

    async function free(port) {
      if (await listening('127.0.0.1', port) || await listening('::1', port)) return { ok: false, code: 'EADDRINUSE' };
      const a = await bind('127.0.0.1', port);
      if (!a.ok) return a;
      return bind('0.0.0.0', port);
    }

    (async () => {
      for (const port of candidates) {
        const res = await free(port);
        if (res.ok) { console.log(JSON.stringify({ port, reuse: false })); return; }
        if (res.code === 'EADDRINUSE' && allowReuse && (explicitPort !== null || port === ${PREFERRED_PORT})) {
          const bad = await mismatch(port);
          if (!bad) { console.log(JSON.stringify({ port, reuse: true })); return; }
          console.error('Port ' + port + ' is in use and cannot be reused: ' + bad);
          if (explicitPort !== null) process.exit(2);
          continue;
        }
        if (explicitPort !== null) { console.error('Port ' + port + ' is unavailable (' + res.code + ').'); process.exit(2); }
      }
      if (explicitPort === null) {
        // Default mode: all fixed candidates are taken, so ask the OS for a free port.
        const wild = await bind('0.0.0.0', 0);
        if (wild.ok && !(await listening('127.0.0.1', wild.port)) && !(await listening('::1', wild.port))) {
          console.log(JSON.stringify({ port: wild.port, reuse: false }));
          return;
        }
      }
      console.error('No free local port found among: ' + candidates.join(', '));
      process.exit(3);
    })();
  `;
  try {
    return JSON.parse(execFileSync(process.execPath, ['-e', script], { encoding: 'utf8', timeout: 20000, stdio: ['ignore', 'pipe', 'pipe'] }).trim());
  } catch (error) {
    throw new Error(String(error.stderr || error.message).trim());
  }
}

function readHandoff() {
  // Ignore anything malformed or not written by this runner; the runner then picks a port itself.
  try {
    const handoff = JSON.parse(process.env[HANDOFF] || 'null');
    if (handoff && typeof handoff === 'object' && handoff.runnerPid === process.ppid && handoff.root === __dirname
      && Number.isInteger(handoff.port) && handoff.port >= 1 && handoff.port <= 65535 && typeof handoff.reuse === 'boolean') {
      return { port: handoff.port, reuse: handoff.reuse };
    }
  } catch { /* fall through */ }
  return null;
}

function resolveTarget() {
  // Worker: use exactly the port the runner already chose (never re-pick a different one).
  const inherited = readHandoff();
  if (inherited) return inherited;
  const explicitPort = process.env.PORT ? parsePort(process.env.PORT, 'PORT') : null;
  const target = probe(explicitPort, process.env.PW_ALLOW_REUSE === '1');
  process.env[HANDOFF] = JSON.stringify({ runnerPid: process.pid, root: __dirname, port: target.port, reuse: target.reuse });
  return target;
}

const target = resolveTarget();

module.exports = defineConfig({
  testDir: './tests',
  testMatch: '**/*.spec.js',
  fullyParallel: false,
  workers: 1,
  use: {
    baseURL: `http://127.0.0.1:${target.port}`,
    viewport: { width: 390, height: 844 },
    deviceScaleFactor: 1,
    isMobile: true,
    hasTouch: true,
    browserName: 'chromium',
    launchOptions
  },
  webServer: {
    command: 'node server.js',
    url: `http://127.0.0.1:${target.port}`,
    env: { ...process.env, PORT: String(target.port) },
    reuseExistingServer: target.reuse
  }
});
