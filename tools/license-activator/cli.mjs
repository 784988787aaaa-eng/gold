#!/usr/bin/env node
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  DEFAULT_KID,
  createLocalStorage,
  formatWhatsAppMessage,
  generateEcKeyPair,
  issueLocalToken,
  verifyLocalToken
} from './core.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const storage = createLocalStorage(process.env.ACTIVATOR_DATA_DIR || __dirname);

function argValue(args, name, fallback = null) {
  const idx = args.indexOf(name);
  if (idx >= 0 && idx + 1 < args.length) return args[idx + 1];
  return fallback;
}

const [, , command, ...rest] = process.argv;

try {
  switch (command) {
    case 'keygen': {
      const kid = argValue(rest, '--kid', DEFAULT_KID);
      const pair = generateEcKeyPair(kid);
      const paths = storage.saveKeyPair(pair);
      console.log(`Generated ECDSA P-256 keypair for kid=${pair.kid}`);
      console.log(`Private key (KEEP SECRET, DO NOT COMMIT): ${paths.privPath}`);
      console.log(`Public key: ${paths.pubPath}`);
      console.log('\nPaste into app/src/main/assets/license_local_ec_public.pem:\n');
      console.log(pair.keyringSnippet);
      break;
    }
    case 'export-pub': {
      const kid = argValue(rest, '--kid', DEFAULT_KID);
      const pub = storage.loadPublicKey(kid);
      console.log(`# kid: ${kid.toUpperCase()}\n${pub.trim()}`);
      break;
    }
    case 'issue': {
      const kid = argValue(rest, '--kid', DEFAULT_KID);
      const deviceCode = argValue(rest, '--device');
      const plan = argValue(rest, '--plan', 'LIFETIME').toUpperCase();
      const trialDays = Number(argValue(rest, '--days', '7'));
      const customerName = argValue(rest, '--customer', '');
      const notes = argValue(rest, '--notes', '');
      const outPath = argValue(rest, '--out', null);

      const privateKeyPem = storage.loadPrivateKey(kid);
      const { token, payload } = issueLocalToken({ privateKeyPem, kid, deviceCode, plan, trialDays });
      storage.appendIssued({
        licenseId: payload.licenseId,
        kid: payload.kid,
        deviceCode: payload.deviceCode,
        plan: payload.plan,
        trialEndsAt: payload.trialEndsAt || null,
        iat: payload.iat,
        customerName,
        notes,
        token
      });
      if (outPath) {
        fs.writeFileSync(outPath, token, { encoding: 'utf8', mode: 0o600 });
        console.error(`Saved .slic token to ${outPath}`);
      }
      console.log(token);
      if (rest.includes('--whatsapp')) {
        console.log('\n---\n' + formatWhatsAppMessage({ token, customerName, plan, trialDays, deviceCode }));
      }
      break;
    }
    case 'verify': {
      const token = argValue(rest, '--token');
      const kid = argValue(rest, '--kid', DEFAULT_KID);
      const device = argValue(rest, '--device', null);
      const pubPath = argValue(rest, '--pub', null);
      const publicKeyPem = pubPath ? fs.readFileSync(pubPath, 'utf8') : storage.loadPublicKey(kid);
      const result = verifyLocalToken({ token, publicKeyPem, expectedDeviceCode: device });
      console.log(JSON.stringify(result, null, 2));
      process.exit(result.valid ? 0 : 1);
      break;
    }
    default: {
      console.log(`Usage:
  node cli.mjs keygen --kid LOCAL2
  node cli.mjs export-pub --kid LOCAL2
  node cli.mjs issue --kid LOCAL2 --device SLD-XXXX-XXXX-XXXX --plan LIFETIME|TRIAL [--days 7] [--customer "Name"] [--notes "..."] [--out file.slic] [--whatsapp]
  node cli.mjs verify --token SLK1... [--kid LOCAL2 | --pub path.pem] [--device SLD-...]`);
      process.exit(command ? 1 : 0);
    }
  }
} catch (err) {
  console.error(`Error: ${err.message}`);
  process.exit(1);
}
