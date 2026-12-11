// Checks invoices with the browser checker in a real Chromium and compares the verdicts.
//
//   node scripts/browser-checker-test.mjs <site directory> <file.pdf>=<valid|invalid|failed>[:RULE,...] ...
//
// Example: invoice.pdf=valid  tampered.pdf=invalid:VIS-08,BR-CO-15
//
// The page is served from a local server on 127.0.0.1. The test fails if the page asks for anything
// that is not a file of the site, logs an error, or gives another verdict or other rules than
// expected. Needs the npm package playwright with its Chromium, installed in the current directory
// (scripts/browser-checker-smoke-test.sh installs it into build/browser-test).

import { createServer } from 'node:http';
import { readFile, stat } from 'node:fs/promises';
import { extname, join, normalize, resolve, sep } from 'node:path';
import { createRequire } from 'node:module';

// Resolved from the current directory, where the smoke test has installed it.
const { chromium } = createRequire(join(process.cwd(), 'package.json'))('playwright');

const [siteArgument, ...cases] = process.argv.slice(2);
if (!siteArgument || cases.length === 0) {
  console.error('Usage: node scripts/browser-checker-test.mjs <site directory> <file.pdf>=<verdict>[:RULES] ...');
  process.exit(2);
}
const site = resolve(siteArgument);

const TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.bcmap': 'application/octet-stream',
};

const server = createServer(async (request, response) => {
  const path = normalize(join(site, decodeURIComponent(new URL(request.url, 'http://x').pathname)));
  try {
    if (request.method !== 'GET' || !(path === site || path.startsWith(site + sep))) {
      throw new Error('refused');
    }
    const file = (await stat(path)).isDirectory() ? join(path, 'index.html') : path;
    response.writeHead(200, { 'Content-Type': TYPES[extname(file)] || 'application/octet-stream' });
    response.end(await readFile(file));
  } catch {
    response.writeHead(404);
    response.end();
  }
});
await new Promise((done) => server.listen(0, '127.0.0.1', done));
const origin = `http://127.0.0.1:${server.address().port}`;

const failures = [];
const browser = await chromium.launch();
try {
  const page = await browser.newPage();
  page.on('console', (message) => {
    if (message.type() === 'error') {
      failures.push(`console error: ${message.text()}`);
    }
  });
  page.on('pageerror', (error) => failures.push(`page error: ${error.message}`));
  page.on('request', (request) => {
    const url = request.url();
    if (!url.startsWith(origin + '/') && !url.startsWith('blob:') && !url.startsWith('data:')) {
      failures.push(`request outside the site: ${request.method()} ${url}`);
    } else if (request.method() !== 'GET') {
      failures.push(`request that is not GET: ${request.method()} ${url}`);
    }
  });
  await page.goto(`${origin}/index.html`);

  for (const testCase of cases) {
    const [file, expectation] = testCase.split('=');
    const [verdict, rules] = expectation.split(':');
    await page.setInputFiles('#files', file);
    const report = page.locator('.report').first();
    await report.locator('.verdict:not(.pending)').waitFor({ timeout: 60000 });
    const shown = await report.locator('.verdict').getAttribute('class');
    const found = await report.locator('.rule').allTextContents();
    const text = (await report.innerText()).replace(/\s+/g, ' ');
    // Copied issues must read "rule path message", not "rulepathmessage".
    for (const item of await report.locator('.issues li').allTextContents()) {
      if (!/^\S+ +\S.* \S/.test(item)) {
        failures.push(`${file}: the parts of an issue run together when copied: ${item}`);
      }
    }
    console.log(`${file}: ${shown.replace('verdict ', '')} ${found.join(',')}`);
    if (!shown.split(' ').includes(verdict)) {
      failures.push(`${file}: expected ${verdict}, the page says: ${text}`);
    }
    const expected = rules ? rules.split(',') : [];
    if (expected.slice().sort().join(',') !== found.slice().sort().join(',')) {
      failures.push(`${file}: expected the rules [${expected}], the page shows [${found}]`);
    }
  }
} finally {
  await browser.close();
  server.close();
}

if (failures.length > 0) {
  console.error(failures.join('\n'));
  process.exit(1);
}
console.log('The browser checker gave the expected verdicts.');
