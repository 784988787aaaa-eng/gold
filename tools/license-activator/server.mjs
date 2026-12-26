import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  DEFAULT_KID,
  createLocalStorage,
  formatWhatsAppMessage,
  generateEcKeyPair,
  isValidDeviceCode,
  issueLocalToken,
  normalizeDeviceCode,
  verifyLocalToken
} from './core.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.ACTIVATOR_PORT || 4177);
const HOST = '127.0.0.1';
const storage = createLocalStorage(process.env.ACTIVATOR_DATA_DIR || __dirname);
const indexHtml = fs.readFileSync(path.join(__dirname, 'ui', 'index.html'), 'utf8');

function sendJson(res, status, data) {
  const body = JSON.stringify(data);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff'
  });
  res.end(body);
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on('data', (chunk) => {
      total += chunk.length;
      if (total > 64 * 1024) {
        req.destroy();
        reject(new Error('حجم الطلب يتجاوز الحد المسموح'));
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      try {
        const text = Buffer.concat(chunks).toString('utf8').trim();
        resolve(text ? JSON.parse(text) : {});
      } catch {
        reject(new Error('بيانات JSON غير صالحة'));
      }
    });
    req.on('error', reject);
  });
}

function isAllowedHost(req) {
  const host = String(req.headers.host || '');
  return host === `${HOST}:${PORT}` || host === `localhost:${PORT}` || host === HOST || host === 'localhost';
}

function isAllowedOrigin(req) {
  const origin = req.headers.origin;
  if (!origin) return true;
  return origin === `http://${HOST}:${PORT}` || origin === `http://localhost:${PORT}`;
}

const server = http.createServer(async (req, res) => {
  if (!isAllowedHost(req) || (req.method !== 'GET' && !isAllowedOrigin(req))) {
    sendJson(res, 403, { error: 'Forbidden host or origin header' });
    return;
  }

  const url = new URL(req.url || '/', `http://${HOST}:${PORT}`);

  try {
    if (req.method === 'GET' && url.pathname === '/') {
      res.writeHead(200, {
        'Content-Type': 'text/html; charset=utf-8',
        'Cache-Control': 'no-store',
        'X-Content-Type-Options': 'nosniff',
        'X-Frame-Options': 'DENY',
        'Content-Security-Policy': "default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'"
      });
      res.end(indexHtml);
      return;
    }

    if (req.method === 'GET' && url.pathname === '/api/state') {
      sendJson(res, 200, {
        keys: storage.listKeys(),
        issued: storage.listIssued()
      });
      return;
    }

    if (req.method === 'POST' && url.pathname === '/api/validate-device') {
      const body = await readJsonBody(req);
      const normalized = normalizeDeviceCode(body.deviceCode || '');
      sendJson(res, 200, { normalized, valid: isValidDeviceCode(normalized) });
      return;
    }

    if (req.method === 'POST' && url.pathname === '/api/keys/generate') {
      const body = await readJsonBody(req);
      const kid = String(body.kid || DEFAULT_KID).trim().toUpperCase();
      const pair = generateEcKeyPair(kid);
      storage.saveKeyPair(pair);
      // Never return privateKeyPem over HTTP!
      sendJson(res, 201, {
        kid: pair.kid,
        fingerprint: pair.fingerprint,
        publicKeyPem: pair.publicKeyPem,
        keyringSnippet: pair.keyringSnippet
      });
      return;
    }

    if (req.method === 'POST' && url.pathname === '/api/issue') {
      const body = await readJsonBody(req);
      const kid = String(body.kid || DEFAULT_KID).trim().toUpperCase();
      const deviceCode = normalizeDeviceCode(body.deviceCode || '');
      const plan = String(body.plan || 'LIFETIME').trim().toUpperCase();
      const trialDays = Number(body.trialDays || 7);
      const customerName = String(body.customerName || '').trim().slice(0, 120);
      const notes = String(body.notes || '').trim().slice(0, 400);

      const privateKeyPem = storage.loadPrivateKey(kid);
      const { token, payload } = issueLocalToken({
        privateKeyPem,
        kid,
        deviceCode,
        plan,
        trialDays
      });

      const record = {
        licenseId: payload.licenseId,
        kid: payload.kid,
        deviceCode: payload.deviceCode,
        plan: payload.plan,
        trialDays: payload.plan === 'TRIAL' ? Math.round(trialDays) : null,
        trialEndsAt: payload.trialEndsAt || null,
        iat: payload.iat,
        customerName,
        notes,
        token
      };
      storage.appendIssued(record);

      const whatsappMessage = formatWhatsAppMessage({
        token,
        customerName,
        plan: payload.plan,
        trialDays: Math.round(trialDays),
        deviceCode: payload.deviceCode
      });

      sendJson(res, 201, { record, whatsappMessage });
      return;
    }

    if (req.method === 'POST' && url.pathname === '/api/verify') {
      const body = await readJsonBody(req);
      const kid = String(body.kid || DEFAULT_KID).trim().toUpperCase();
      const publicKeyPem = body.publicKeyPem
        ? String(body.publicKeyPem)
        : storage.loadPublicKey(kid);
      const result = verifyLocalToken({
        token: body.token || '',
        publicKeyPem,
        expectedDeviceCode: body.expectedDeviceCode || null
      });
      sendJson(res, 200, result);
      return;
    }

    sendJson(res, 404, { error: 'Not found' });
  } catch (err) {
    sendJson(res, 400, { error: err?.message || 'حدث خطأ غير متوقع' });
  }
});

server.listen(PORT, HOST, () => {
  console.log(`SmartLedger License Activator running offline at http://${HOST}:${PORT}`);
  console.log(`Local keys dir (gitignored): ${storage.keysDir}`);
  console.log(`Local registry (gitignored): ${storage.registryPath}`);
});
