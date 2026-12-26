import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import {
  createLocalStorage,
  formatDeviceCodeFromDigest,
  formatWhatsAppMessage,
  generateEcKeyPair,
  isValidDeviceCode,
  issueLocalToken,
  verifyLocalToken
} from '../core.mjs';

function makeDeviceCode(seed) {
  const digest = crypto.createHash('sha256').update(seed).digest();
  return formatDeviceCodeFromDigest(digest);
}

test('device code format and Mod-32 check character detect typos', () => {
  const code = makeDeviceCode('device-alpha-1');
  assert.match(code, /^SLD-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$/);
  assert.equal(isValidDeviceCode(code), true);
  assert.equal(isValidDeviceCode(`\u200F ${code.toLowerCase()} \u200E`), true);

  const mutated = code.slice(0, -1) + (code.endsWith('A') ? 'B' : 'A');
  assert.equal(isValidDeviceCode(mutated), false);
});

test('issued SLK1 LIFETIME token is compact, verifies, and rejects tampering/wrong device', () => {
  const pair = generateEcKeyPair('LOCAL2');
  const devA = makeDeviceCode('dev-A');
  const devB = makeDeviceCode('dev-B');
  const { token, payload } = issueLocalToken({
    privateKeyPem: pair.privateKeyPem,
    kid: 'LOCAL2',
    deviceCode: devA,
    plan: 'LIFETIME',
    iatMs: 1_750_000_000_000
  });

  assert.ok(token.startsWith('SLK1.'));
  assert.ok(token.length < 360, `Expected compact token < 360 chars, got ${token.length}`);

  const ok = verifyLocalToken({ token, publicKeyPem: pair.publicKeyPem, expectedDeviceCode: devA });
  assert.equal(ok.valid, true);
  assert.equal(ok.payload.licenseId, payload.licenseId);

  const wa = formatWhatsAppMessage({ token, customerName: 'بقالة الخير', plan: 'LIFETIME', deviceCode: devA });
  assert.equal(verifyLocalToken({ token: wa, publicKeyPem: pair.publicKeyPem, expectedDeviceCode: devA }).valid, true);

  assert.equal(verifyLocalToken({ token, publicKeyPem: pair.publicKeyPem, expectedDeviceCode: devB }).valid, false);

  const parts = token.split('.');
  const tamperedPayload = parts[1].slice(0, 3) + (parts[1][3] === 'A' ? 'B' : 'A') + parts[1].slice(4);
  assert.equal(verifyLocalToken({ token: `${parts[0]}.${tamperedPayload}.${parts[2]}`, publicKeyPem: pair.publicKeyPem }).valid, false);

  const otherPair = generateEcKeyPair('LOCAL2');
  assert.equal(verifyLocalToken({ token, publicKeyPem: otherPair.publicKeyPem }).valid, false);
});

test('issued SLK1 TRIAL token enforces expiry window', () => {
  const pair = generateEcKeyPair('LOCAL3');
  const dev = makeDeviceCode('dev-trial');
  const iat = 1_750_000_000_000;
  const { token } = issueLocalToken({
    privateKeyPem: pair.privateKeyPem,
    kid: 'LOCAL3',
    deviceCode: dev,
    plan: 'TRIAL',
    trialDays: 7,
    iatMs: iat
  });

  assert.equal(verifyLocalToken({ token, publicKeyPem: pair.publicKeyPem, expectedDeviceCode: dev, nowMs: iat + 86_400_000 }).valid, true);
  const expired = verifyLocalToken({ token, publicKeyPem: pair.publicKeyPem, expectedDeviceCode: dev, nowMs: iat + 8 * 86_400_000 });
  assert.equal(expired.valid, false);
  assert.equal(expired.expired, true);
});

test('local storage refuses overwriting existing kid and stores private key with restricted mode', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'sl-act-'));
  try {
    const storage = createLocalStorage(tmpDir);
    const pair = generateEcKeyPair('LOCAL2');
    const saved = storage.saveKeyPair(pair);
    const stat = fs.statSync(saved.privPath);
    assert.equal(stat.mode & 0o077, 0);
    assert.throws(() => storage.saveKeyPair(pair));
    assert.equal(storage.listKeys().length, 1);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('cross-language parity: Java SHA256withECDSA (Android LicenseCrypto verifier) accepts activator SLK1 token', () => {
  const pair = generateEcKeyPair('LOCAL2');
  const dev = makeDeviceCode('cross-lang-device');
  const { token } = issueLocalToken({
    privateKeyPem: pair.privateKeyPem,
    kid: 'LOCAL2',
    deviceCode: dev,
    plan: 'LIFETIME',
    iatMs: 1_750_000_000_000
  });

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'sl-java-'));
  try {
    const javaFile = path.join(tmpDir, 'VerifySlk1.java');
    fs.writeFileSync(javaFile, `
import java.io.ByteArrayOutputStream;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
public class VerifySlk1 {
  static byte[] unsignedToDer(byte[] b) {
    int s = 0; while (s < b.length - 1 && b[s] == 0) s++;
    byte[] sl = java.util.Arrays.copyOfRange(b, s, b.length);
    if ((sl[0] & 0x80) != 0) {
      byte[] out = new byte[sl.length + 1]; System.arraycopy(sl, 0, out, 1, sl.length); return out;
    }
    return sl;
  }
  static byte[] rawToDer(byte[] raw) {
    byte[] r = unsignedToDer(java.util.Arrays.copyOfRange(raw, 0, 32));
    byte[] s = unsignedToDer(java.util.Arrays.copyOfRange(raw, 32, 64));
    int len = 2 + r.length + 2 + s.length;
    ByteArrayOutputStream o = new ByteArrayOutputStream();
    o.write(0x30); if (len >= 128) o.write(0x81); o.write(len);
    o.write(0x02); o.write(r.length); o.write(r, 0, r.length);
    o.write(0x02); o.write(s.length); o.write(s, 0, s.length);
    return o.toByteArray();
  }
  public static void main(String[] args) throws Exception {
    String pubClean = args[0].replaceAll("-----[^-]+-----", "").replaceAll("\\\\s+", "");
    PublicKey pk = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(pubClean)));
    String[] p = args[1].split("\\\\.");
    byte[] rawSig = Base64.getUrlDecoder().decode(p[2]);
    Signature v = Signature.getInstance("SHA256withECDSA");
    v.initVerify(pk);
    v.update((p[0] + "." + p[1]).getBytes("UTF-8"));
    if (!v.verify(rawToDer(rawSig))) throw new RuntimeException("INVALID_SIGNATURE");
    System.out.println("JAVA_VERIFY_OK");
  }
}
`);
    const out = execFileSync('java', [javaFile, pair.publicKeyPem, token], { encoding: 'utf8' }).trim();
    assert.equal(out, 'JAVA_VERIFY_OK');
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});
