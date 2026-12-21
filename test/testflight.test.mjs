// scripts/testflight.mjs picks a build by version and build number (DECISIONS 410): build numbers start again at 1 with
// each version, so "build 1" alone is several builds. The script itself runs, against a stand-in for App Store Connect
// that filters as the real one does; nothing leaves the machine.
import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { generateKeyPairSync } from 'node:crypto';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';

const SCRIPT = path.resolve(import.meta.dirname, '../scripts/testflight.mjs');
const dir = mkdtempSync(path.join(tmpdir(), 'testflight-'));
after(() => rmSync(dir, { recursive: true, force: true }));

const keyPath = path.join(dir, 'key.p8');
writeFileSync(keyPath, generateKeyPairSync('ec', { namedCurve: 'P-256' }).privateKey.export({ type: 'pkcs8', format: 'pem' }));

// Two versions, each with a build 1, the older one first, and one build still processing.
const asc = path.join(dir, 'asc.mjs');
const writes = path.join(dir, 'writes');
writeFileSync(asc, `
import { appendFileSync } from 'node:fs';
const builds = [
  { id: 'old-1', short: '0.7.0', build: '1' },
  { id: 'new-1', short: '0.7.1', build: '1' },
];
const inGroup = new Set();
const answer = (body, status = 200) => new Response(body && JSON.stringify(body), { status });
globalThis.fetch = async (address, init) => {
  const url = new URL(address);
  const q = (name) => url.searchParams.get('filter[' + name + ']');
  if (init?.method === 'POST') {
    const id = JSON.parse(init.body).data[0].id;
    appendFileSync(${JSON.stringify(writes)}, url.pathname + ' ' + id + '\\n');
    inGroup.add(id);
    return answer(null, 204);
  }
  if (url.pathname === '/v1/apps') return answer({ data: [{ id: 'app' }] });
  if (url.pathname === '/v1/betaGroups') {
    return answer({ data: [{ id: 'g', attributes: { name: q('name'), isInternalGroup: q('name') !== 'Public', hasAccessToAllBuilds: false } }] });
  }
  if (url.pathname === '/v1/builds') {
    const found = builds.filter((b) => (q('version') ?? b.build) === b.build && (q('preReleaseVersion.version') ?? b.short) === b.short);
    return answer({
      data: found.map((b) => ({
        type: 'builds', id: b.id, attributes: { version: b.build, processingState: 'VALID', expired: false },
        relationships: {
          preReleaseVersion: { data: { id: 'v' + b.short } }, buildBetaDetail: { data: { id: 'd' + b.id } },
          betaGroups: { data: inGroup.has(b.id) ? [{ id: 'g' }] : [] },
        },
      })),
      included: [
        ...found.map((b) => ({ type: 'preReleaseVersions', id: 'v' + b.short, attributes: { version: b.short, platform: 'TV_OS' } })),
        ...found.map((b) => ({ type: 'buildBetaDetails', id: 'd' + b.id, attributes: { internalBuildState: 'READY_FOR_BETA_TESTING' } })),
        { type: 'betaGroups', id: 'g', attributes: { name: 'Family' } },
      ],
    });
  }
  return answer({ errors: [{ detail: 'not in the stand-in: ' + address }] }, 404);
};
`);

function run(...args) {
  rmSync(writes, { force: true });
  const { status, stdout, stderr } = spawnSync(process.execPath, ['--import', asc, SCRIPT, ...args], {
    encoding: 'utf8', timeout: 20_000,
    env: { PATH: process.env.PATH, ASC_KEY_ID: 'KEY', ASC_ISSUER_ID: 'issuer', ASC_KEY_PATH: keyPath },
  });
  let written = '';
  try { written = readFileSync(writes, 'utf8'); } catch { /* nothing was written */ }
  return { status, stdout, stderr, written };
}

test('status reads the build of the version asked for', () => {
  for (const [version, id] of [['0.7.0', 'old-1'], ['0.7.1', 'new-1']]) {
    const { status, stdout, stderr } = run('status', version, '1');
    assert.equal(status, 0, stderr);
    const found = JSON.parse(stdout);
    assert.deepEqual([found.id, found.short, found.version], [id, version, '1']);
  }
});

test('status says a build that is not there is not there, never another version\'s', () => {
  const { status, stdout, stderr } = run('status', '0.8.0', '1');
  assert.equal(status, 0, stderr);
  assert.deepEqual(JSON.parse(stdout), { short: '0.8.0', version: '1', processing: 'not yet visible' });
});

test('release puts the version asked for in the group, and only that', () => {
  const { status, stdout, stderr, written } = run('release', '0.7.1', '1', 'Family');
  assert.equal(status, 0, stderr);
  assert.equal(written, '/v1/betaGroups/g/relationships/builds new-1\n');
  const read = JSON.parse(stdout);
  assert.deepEqual([read.id, read.groups], ['new-1', ['Family']]);
});

test('release refuses an external group', () => {
  const { status, stderr, written } = run('release', '0.7.1', '1', 'Public');
  assert.notEqual(status, 0);
  assert.match(stderr, /external group/);
  assert.equal(written, '');
});

test('a build number without its version is refused, and nothing is written', () => {
  for (const args of [['status', '1'], ['release', '1', 'Family'], ['status', '1', '0.7.1'], ['release', '0.7.1', '1']]) {
    const { status, stderr, written } = run(...args);
    assert.equal(status, 2, args.join(' '));
    assert.match(stderr, /<version> <build>/);
    assert.equal(written, '');
  }
});
