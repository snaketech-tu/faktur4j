// The browser checker. pdf.js reads the PDF; the checks are the Java code of faktur4j, compiled to
// JavaScript (faktur4j.js). Nothing leaves the browser.

import * as pdfjs from './pdfjs/pdf.min.mjs';
import { check } from './faktur4j.js';

const WORKER_URL = new URL('./pdfjs/pdf.worker.min.mjs', import.meta.url).href;
let workerScript = null;

/**
 * Starts the worker of pdf.js from a blob: address that holds the worker script of this site. A
 * worker started from the address of its script on the server gets the security policy of that
 * file's HTTP headers, and static servers send none; a worker from a blob: address has the policy of
 * this page, and the policy lets workers start from blob: addresses only.
 */
async function startWorker() {
  if (workerScript === null) {
    workerScript = fetch(WORKER_URL).then(async (response) => {
      if (!response.ok) {
        throw new Error(`${WORKER_URL}: ${response.status}`);
      }
      return new Blob([await response.arrayBuffer()], { type: 'text/javascript' });
    });
    // A failed load is tried again with the next PDF.
    workerScript.catch(() => {
      workerScript = null;
    });
  }
  const url = URL.createObjectURL(await workerScript);
  try {
    return new Worker(url, { type: 'module' });
  } finally {
    // The worker took the address when it was created; it is not needed any more.
    URL.revokeObjectURL(url);
  }
}

const TEXTS = {
  en: {
    'subtitle': 'Checks ZUGFeRD and Factur-X invoices in your browser.',
    'privacy-title': 'Your invoice stays on this computer.',
    'privacy-text': 'The check runs entirely in this browser. The page sends nothing anywhere, and its security '
      + 'policy blocks connections to other servers. Once the page is loaded, checking needs no network '
      + 'connection.',
    'drop-title': 'Drop PDF invoices here',
    'drop-hint': 'or click to choose files',
    'about-title': 'What is checked',
    'about-embedding': 'How the XML is embedded: the file name, the Factur-X metadata (XMP), the declared PDF/A-3 '
      + 'and the profile.',
    'about-rules': 'The business rules of EN 16931 and, for XRechnung, of XRechnung, on the embedded XML.',
    'about-visible': 'Whether the visible PDF shows the same invoice as the XML: invoice number, dates, seller and '
      + 'buyer, VAT identifier, totals, VAT amounts and IBAN.',
    'about-limits': 'Not checked here: full PDF/A conformance (use <code>faktur4j verify-pdf</code>, which runs '
      + 'veraPDF) and the relationship and MIME type of the embedded file, which pdf.js cannot see '
      + '(<code>faktur4j validate</code> checks them).',
    'title': 'faktur4j checker: validate ZUGFeRD and Factur-X e-invoices in your browser',
    'made-by': 'A project by',
    'source': 'Source code on GitHub',
    'report-problem': 'Report a problem',
    'footer': 'faktur4j is open source under the Apache License 2.0. PDF reading by pdf.js (Apache License 2.0).',
    'valid': 'Valid',
    'partial': 'Valid as far as checked',
    'partial-summary': 'The relationship and MIME type of the embedded XML cannot be checked here (HYB-13); '
      + '<code>faktur4j validate</code> checks them.',
    'invalid': 'Not valid',
    'failed': 'Cannot be checked',
    'checking': 'Checking…',
    'section-embedding': 'Embedded XML and metadata',
    'section-rules': 'Business rules of the XML',
    'section-visible': 'Visible PDF compared with the XML',
    'no-issues': 'No problems found.',
    'not-checked': 'Not checked, because the embedded invoice cannot be read.',
    'summary': (errors, warnings) => `${errors} error(s), ${warnings} warning(s)`,
    'profile': 'Profile',
    'number': 'Invoice number',
    'issueDate': 'Issue date',
    'seller': 'Seller',
    'buyer': 'Buyer',
    'amountDue': 'Amount due',
    'download-xml': 'Save the embedded XML',
    'not-pdf': 'The file is not a readable PDF',
    'password': 'The PDF is protected by a password.',
  },
  de: {
    'subtitle': 'Prüft ZUGFeRD- und Factur-X-Rechnungen in Ihrem Browser.',
    'privacy-title': 'Ihre Rechnung bleibt auf diesem Computer.',
    'privacy-text': 'Die Prüfung läuft vollständig in diesem Browser. Die Seite sendet nichts, und ihre '
      + 'Sicherheitsrichtlinie sperrt Verbindungen zu anderen Servern. Ist die Seite geladen, braucht die '
      + 'Prüfung keine Netzverbindung.',
    'drop-title': 'PDF-Rechnungen hierher ziehen',
    'drop-hint': 'oder klicken, um Dateien auszuwählen',
    'about-title': 'Was geprüft wird',
    'about-embedding': 'Wie das XML eingebettet ist: Dateiname, Factur-X-Metadaten (XMP), das angegebene PDF/A-3 '
      + 'und das Profil.',
    'about-rules': 'Die Geschäftsregeln der EN 16931 und bei XRechnung die der XRechnung, am eingebetteten XML.',
    'about-visible': 'Ob das sichtbare PDF dieselbe Rechnung zeigt wie das XML: Rechnungsnummer, Daten, Verkäufer '
      + 'und Käufer, USt-IdNr., Summen, Steuerbeträge und IBAN.',
    'about-limits': 'Hier nicht geprüft: die vollständige PDF/A-Konformität (dafür <code>faktur4j verify-pdf</code> '
      + 'mit veraPDF) sowie Beziehung und MIME-Typ der eingebetteten Datei, die pdf.js nicht sieht '
      + '(<code>faktur4j validate</code> prüft sie).',
    'title': 'faktur4j checker: ZUGFeRD- und Factur-X-E-Rechnungen im Browser prüfen',
    'made-by': 'Ein Projekt von',
    'source': 'Quellcode auf GitHub',
    'report-problem': 'Problem melden',
    'footer': 'faktur4j ist Open Source unter der Apache License 2.0. PDF-Lesen mit pdf.js (Apache License 2.0).',
    'valid': 'Gültig',
    'partial': 'Gültig, soweit geprüft',
    'partial-summary': 'Beziehung und MIME-Typ des eingebetteten XML können hier nicht geprüft werden (HYB-13); '
      + '<code>faktur4j validate</code> prüft sie.',
    'invalid': 'Nicht gültig',
    'failed': 'Nicht prüfbar',
    'checking': 'Wird geprüft …',
    'section-embedding': 'Eingebettetes XML und Metadaten',
    'section-rules': 'Geschäftsregeln des XML',
    'section-visible': 'Sichtbares PDF im Vergleich mit dem XML',
    'no-issues': 'Keine Probleme gefunden.',
    'not-checked': 'Nicht geprüft, weil die eingebettete Rechnung nicht gelesen werden kann.',
    'summary': (errors, warnings) => `${errors} Fehler, ${warnings} Warnung(en)`,
    'profile': 'Profil',
    'number': 'Rechnungsnummer',
    'issueDate': 'Rechnungsdatum',
    'seller': 'Verkäufer',
    'buyer': 'Käufer',
    'amountDue': 'Zahlbetrag',
    'download-xml': 'Eingebettetes XML speichern',
    'not-pdf': 'Die Datei ist kein lesbares PDF',
    'password': 'Das PDF ist durch ein Passwort geschützt.',
  },
};

let language = (navigator.language || 'en').toLowerCase().startsWith('de') ? 'de' : 'en';
const reports = [];

function t(key) {
  return TEXTS[language][key];
}

function applyLanguage() {
  document.documentElement.lang = language;
  document.title = t('title');
  for (const node of document.querySelectorAll('[data-text]')) {
    const text = t(node.dataset.text);
    // Only the texts of this file hold markup (<code>); nothing from a PDF goes through here.
    if (text.includes('<code>')) {
      node.innerHTML = text;
    } else {
      node.textContent = text;
    }
  }
  document.getElementById('language').textContent = language === 'de' ? 'EN' : 'DE';
  for (const report of reports) {
    report.render();
  }
}

// ---- reading the PDF ----

function base64(bytes) {
  let binary = '';
  for (let i = 0; i < bytes.length; i += 0x8000) {
    binary += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  }
  return btoa(binary);
}

/** Joins the text runs of a page; runs that touch on one line are joined without a space. */
function pageText(content) {
  let text = '';
  let previous = null;
  for (const item of content.items) {
    if (typeof item.str !== 'string') {
      continue;
    }
    if (previous !== null && !text.endsWith('\n')) {
      const size = Math.max(Math.abs(item.transform[3]), Math.abs(previous.transform[3]), 1);
      const sameLine = Math.abs(item.transform[5] - previous.transform[5]) < size * 0.5;
      const gap = item.transform[4] - (previous.transform[4] + previous.width);
      text += sameLine && Math.abs(gap) < size * 0.15 ? '' : ' ';
    }
    text += item.str;
    if (item.hasEOL) {
      text += '\n';
    }
    previous = item;
  }
  return text;
}

async function facts(data) {
  // One worker for each PDF, ended when it is read, so that PDFs dropped while one is read do not share it.
  const port = await startWorker();
  const worker = new pdfjs.PDFWorker({ port });
  const loading = pdfjs.getDocument({
    data,
    worker,
    isEvalSupported: false,
    enableXfa: false,
    // Only the text is read; nothing is drawn, so no worker for drawing is needed.
    disableWorkerRendering: true,
    cMapUrl: new URL('./pdfjs/cmaps/', import.meta.url).href,
    cMapPacked: true,
  });
  try {
    const pdf = await loading.promise;
    const files = [];
    const attachments = await pdf.getAttachments();
    const entries = attachments instanceof Map ? [...attachments.entries()]
      : Object.entries(attachments || {});
    for (const [id, attachment] of entries) {
      const content = attachment.content || await pdf.getAttachmentContent(id);
      files.push({ name: attachment.filename || id, content: content || new Uint8Array(0) });
    }
    const metadata = await pdf.getMetadata();
    const xmp = metadata.metadata ? metadata.metadata.getRaw() : null;
    const pages = [];
    for (let number = 1; number <= pdf.numPages; number++) {
      const page = await pdf.getPage(number);
      pages.push(pageText(await page.getTextContent()));
      page.cleanup();
    }
    return { files, xmp, text: pages.join('\n') };
  } finally {
    try {
      await loading.destroy();
    } finally {
      worker.destroy();
      port.terminate();
    }
  }
}

async function checkFile(file) {
  const data = new Uint8Array(await file.arrayBuffer());
  let found;
  try {
    found = await facts(data);
  } catch (error) {
    return { failure: error && error.name === 'PasswordException' ? t('password')
      : `${t('not-pdf')}: ${error && error.message ? error.message : error}` };
  }
  // Only XML files can be the invoice; the others (logos, attachments) are passed by name only. Names and
  // contents go as two arrays, so that no character of a name can be taken for a separator.
  const names = found.files.map((f) => f.name);
  const contents = found.files.map((f) => (/\.xml$/i.test(f.name) ? base64(f.content) : ''));
  const xmp = found.xmp === null ? '' : base64(new TextEncoder().encode(found.xmp));
  const result = JSON.parse(check(names, contents, xmp, found.text));
  if (result.fileName) {
    const embedded = found.files.find((f) => f.name.toLowerCase() === result.fileName.toLowerCase());
    result.xml = embedded ? embedded.content : null;
  }
  return result;
}

// ---- showing the result ----

function element(tag, className, text) {
  const node = document.createElement(tag);
  if (className) {
    node.className = className;
  }
  if (text !== undefined && text !== null) {
    node.textContent = text;
  }
  return node;
}

class Report {
  constructor(file) {
    this.file = file;
    this.result = null;
    this.node = document.getElementById('report').content.firstElementChild.cloneNode(true);
  }

  /** Saves the embedded XML through a blob: address that is revoked once the download has started. */
  saveXml() {
    const url = URL.createObjectURL(new Blob([this.result.xml], { type: 'application/xml' }));
    const link = element('a');
    link.href = url;
    link.download = this.result.fileName;
    document.body.append(link);
    link.click();
    link.remove();
    // The browser has taken the address when the click returns; a moment later it is no longer needed.
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  render() {
    const node = this.node;
    node.querySelector('.file').textContent = this.file.name;
    const verdict = node.querySelector('.verdict');
    const summary = node.querySelector('.summary');
    const invoice = node.querySelector('.invoice');
    const sections = node.querySelector('.sections');
    const actions = node.querySelector('.actions');
    invoice.replaceChildren();
    sections.replaceChildren();
    actions.replaceChildren();
    const result = this.result;
    if (result === null) {
      verdict.className = 'verdict pending';
      verdict.textContent = t('checking');
      summary.textContent = '';
      return;
    }
    if (result.failure) {
      verdict.className = 'verdict failed';
      verdict.textContent = t('failed');
      summary.textContent = result.failure;
      return;
    }
    const issues = result.sections.flatMap((section) => section.issues);
    const errors = issues.filter((issue) => issue.severity === 'error').length;
    // A valid report that could not check every rule here is never shown as plainly valid.
    const state = !result.valid ? 'invalid' : result.complete ? 'valid' : 'partial';
    verdict.className = `verdict ${state}`;
    verdict.textContent = t(state);
    summary.textContent = t('summary')(errors, issues.length - errors);
    if (state === 'partial') {
      const note = element('span', 'partial-note');
      // Only the texts of this file hold markup (<code>); nothing from a PDF goes through here.
      note.innerHTML = t('partial-summary');
      summary.append(' ', note);
    }
    if (result.invoice) {
      const rows = [
        ['profile', result.profile],
        ['number', result.invoice.number],
        ['issueDate', result.invoice.issueDate],
        ['seller', result.invoice.seller],
        ['buyer', result.invoice.buyer],
        ['amountDue', result.invoice.amountDue === null ? null
          : `${result.invoice.amountDue} ${result.invoice.currency || ''}`.trim()],
      ];
      for (const [key, value] of rows) {
        if (value) {
          invoice.append(element('dt', null, t(key)), element('dd', null, value));
        }
      }
    }
    for (const section of result.sections) {
      const box = element('section', 'section');
      const sectionErrors = section.issues.filter((issue) => issue.severity === 'error').length;
      const state = sectionErrors > 0 ? 'bad' : section.issues.length > 0 ? 'warn' : 'good';
      box.append(element('h3', state, t(`section-${section.id}`)));
      if (section.id !== 'embedding' && !result.invoice) {
        box.append(element('p', 'muted', t('not-checked')));
      } else if (section.issues.length === 0) {
        box.append(element('p', 'muted', t('no-issues')));
      } else {
        const list = element('ul', 'issues');
        for (const issue of section.issues) {
          const item = element('li', issue.severity);
          // The spaces between the parts keep copied text readable; the grid does not show them.
          item.append(element('span', 'rule', issue.rule), ' ', element('span', 'path', issue.path), ' ',
            element('span', 'message', issue.message));
          list.append(item);
        }
        box.append(list);
      }
      sections.append(box);
    }
    if (result.xml && result.xml.length > 0) {
      const button = element('button', 'button', t('download-xml'));
      button.type = 'button';
      button.addEventListener('click', () => this.saveXml());
      actions.append(button);
    }
  }
}

async function checkFiles(fileList) {
  const results = document.getElementById('results');
  for (const file of fileList) {
    const report = new Report(file);
    reports.push(report);
    results.prepend(report.node);
    report.render();
    try {
      report.result = await checkFile(file);
    } catch (error) {
      report.result = { failure: String(error && error.message ? error.message : error) };
    }
    report.render();
  }
}

// ---- wiring ----

const drop = document.getElementById('drop');
const input = document.getElementById('files');
input.addEventListener('change', () => {
  checkFiles([...input.files]);
  input.value = '';
});
drop.addEventListener('keydown', (event) => {
  if (event.key === 'Enter' || event.key === ' ') {
    event.preventDefault();
    input.click();
  }
});
for (const name of ['dragenter', 'dragover']) {
  drop.addEventListener(name, (event) => {
    event.preventDefault();
    drop.classList.add('over');
  });
}
for (const name of ['dragleave', 'drop']) {
  drop.addEventListener(name, () => drop.classList.remove('over'));
}
drop.addEventListener('drop', (event) => {
  event.preventDefault();
  checkFiles([...event.dataTransfer.files]);
});
// A file dropped beside the drop zone would otherwise be opened by the browser.
window.addEventListener('dragover', (event) => event.preventDefault());
window.addEventListener('drop', (event) => event.preventDefault());
document.getElementById('language').addEventListener('click', () => {
  language = language === 'de' ? 'en' : 'de';
  applyLanguage();
});
applyLanguage();
