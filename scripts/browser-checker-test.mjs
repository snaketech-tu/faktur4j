// Checks invoices with the browser checker in a real Chromium and compares the verdicts.
//
//   node scripts/browser-checker-test.mjs <site directory> <file.pdf>=<valid|partial|invalid|failed>[:RULE,...] ...
//                                         [<invoice.xml>=xml]
//
// Example: invoice.pdf=partial:HYB-13  tampered.pdf=invalid:VIS-08,BR-CO-15,HYB-13
//
// "partial" is the verdict of a PDF that is valid as far as the page can check it. An XML file with
// "=xml" is a valid Cross Industry Invoice; the test hands it and changed copies of it to the checks of
// the page directly, to try the XML parser of the page: a deeply nested document, a document that is
// not well-formed, an element named parsererror of its own, a file name with U+0000.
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

/** Hands an invoice XML and changed copies of it to the checks of the page and looks at HYB-02. */
async function parserChecks(page, file) {
  const xml = await readFile(file, 'utf8');
  const end = '</rsm:CrossIndustryInvoice>';
  if (!xml.includes(end)) {
    failures.push(`${file}: not a Cross Industry Invoice with the prefix rsm`);
    return;
  }
  const documents = {
    unchanged: ['factur-x.xml', xml],
    // An element of that name in a namespace of its own is content, not an error of the parser.
    ownParsererror: ['factur-x.xml', xml.replace(end,
      '<x:parsererror xmlns:x="urn:example:own">content</x:parsererror><parsererror>content</parsererror>' + end)],
    notWellFormed: ['factur-x.xml', xml.replace(end, '')],
    // Nested as deeply as Chromium parses, for the walk through the tree, and deeper than it parses.
    deep: ['factur-x.xml', '<a>'.repeat(5000) + '</a>'.repeat(5000)],
    tooDeep: ['factur-x.xml', '<a>'.repeat(100000) + '</a>'.repeat(100000)],
    // With the old framing of the files, U+0000 in a name started the next file.
    nulInName: [`logo.png\u0000${xml}\u0000factur-x.xml`, ''],
  };
  const results = await page.evaluate(async (docs) => {
    const { check } = await import('./faktur4j.js');
    const base64 = (text) => {
      const bytes = new TextEncoder().encode(text);
      let binary = '';
      for (let i = 0; i < bytes.length; i += 0x8000) {
        binary += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
      }
      return btoa(binary);
    };
    const out = {};
    for (const [key, [name, text]] of Object.entries(docs)) {
      out[key] = JSON.parse(check([name], [base64(text)], '', ''));
    }
    return out;
  }, documents);
  const embedding = (result) => (result.failure ? [`failure: ${result.failure}`]
    : result.sections[0].issues.map((issue) => issue.rule));
  const expect = (key, test, what) => {
    const rules = embedding(results[key]);
    console.log(`${file} ${key}: ${rules.join(',')}`);
    if (!test(rules)) {
      failures.push(`${file} ${key}: expected ${what}, the page reports [${rules}]`);
    }
  };
  expect('unchanged', (r) => !r.includes('HYB-02') && r.includes('HYB-13'), 'no HYB-02, and HYB-13');
  expect('ownParsererror', (r) => !r.includes('HYB-02') && r.includes('HYB-13'), 'no HYB-02, and HYB-13');
  expect('notWellFormed', (r) => r.includes('HYB-02'), 'HYB-02');
  expect('deep', (r) => r.includes('HYB-02'), 'HYB-02');
  expect('tooDeep', (r) => r.includes('HYB-02'), 'HYB-02');
  expect('nulInName', (r) => r.length > 0 && r[0] === 'HYB-01', 'HYB-01');
}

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
    if (expectation === 'xml') {
      await parserChecks(page, file);
      continue;
    }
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
    // The embedded XML can be saved; the page makes a blob: address for it only when asked.
    const save = report.locator('.actions button');
    if (await save.count() > 0) {
      const [download] = await Promise.all([page.waitForEvent('download'), save.click()]);
      const saved = await readFile(await download.path(), 'utf8');
      if (!/^\S+\.xml$/.test(download.suggestedFilename()) || !saved.includes('CrossIndustryInvoice')) {
        failures.push(`${file}: the saved XML is ${download.suggestedFilename()}, ${saved.length} characters`);
      }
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
