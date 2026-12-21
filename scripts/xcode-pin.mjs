#!/usr/bin/env node
// xcode-pin: hold this repo to the Xcode and the minimum OS versions that
// scripts/xcode.sh pins. From devkit's templates/xcode-pin.mjs; the why is
// devkit's PLAN.md › iOS design (step 11) › Latest OS, pinned.
//   scripts/xcode-pin.mjs
// Reads the files git knows here (tracked, or new and not ignored) and fails on
//   below-minimum  a deployment target below the pin's minimum for its OS, in
//                  an XcodeGen spec, a .pbxproj, an .xcconfig or Package.swift
//   unpinned       an xcodebuild the pin hasn't been sourced for (one
//                  finding a file, at the first, with a count): in a
//                  script, `. scripts/xcode.sh` before it; in a Makefile,
//                  on its recipe line; in a workflow, in its step's run, or
//                  DEVELOPER_DIR set to the pinned path for the workflow or
//                  the job (a step's env counts for its job)
//   other-xcode    a path to an Xcode that isn't the pinned one
//   unread         a deployment target it can't read (its OS, or an alias,
//                  a variable or a map over several lines): never a pass
// Tests, docs, Swift sources and vendored code are left out, and a comment
// never matches. An exception names its rule and says why, at the end of the
// line, or on a line of its own just above it (or above a deploymentTarget
// map, for the OSes in it):
//   # xcode-pin: allow below-minimum: a public app, for Apple TVs still on 18
// or once for a whole file, anywhere in it:
//   # xcode-pin: allow-file unpinned: sourced only after the pin
// One on a deployment target in an XcodeGen spec covers that OS in the
// project generated beside it (<spec's folder>/<name>.xcodeproj) too.
// Exit 0 clean, 1 findings or nothing to check, 2 usage.
import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync, statSync } from 'node:fs';
import { join } from 'node:path';

const PIN = 'scripts/xcode.sh';
const SELF = 'scripts/xcode-pin.mjs';
const RULES = new Set(['below-minimum', 'unpinned', 'other-xcode', 'unread']);
// xcode.sh's MIN_ names, build settings' prefixes and XcodeGen's names, to one OS name each.
const BY_MIN = { IOS: 'iOS', WATCHOS: 'watchOS', TVOS: 'tvOS', MACOS: 'macOS', VISIONOS: 'visionOS' };
const BY_SETTING = { IPHONEOS: 'iOS', WATCHOS: 'watchOS', TVOS: 'tvOS', MACOSX: 'macOS', XROS: 'visionOS' };
const BY_NAME = Object.fromEntries(Object.values(BY_MIN).map((os) => [os.toLowerCase(), os]));
const VERSION = '(\\d+(?:\\.\\d+){0,2})';
const IS_VERSION = new RegExp(`^${VERSION}$`);
// A build setting, conditional ones ([sdk=…]) too; its value is read after.
const SETTING_RE = /\b(IPHONEOS|WATCHOS|TVOS|MACOSX|XROS)_DEPLOYMENT_TARGET(?:\[[^\]\n]*\])?["']?\s*[:=]\s*["']?([^\s;"',}]*)/g;
const PACKAGE_RE = /\.(iOS|watchOS|tvOS|macOS|visionOS)\(\s*(?:\.v(\d+)(?:_(\d+))?|"(\d+(?:\.\d+){0,2})")/g;
const XCODE_RE = /\/Applications\/Xcode[^/\s"'`;:)]*\.app/g;
const CALL_RE = /\bxcodebuild(?![\w.-])/g;
const VENDORED = /(?:^|\/)(?:node_modules|Pods|Carthage|\.build|SourcePackages|DerivedData|vendor)\//;

const SKIP_DIR = /(?:^|\/)(?:[^/]*Tests|test|tests|__tests__|spec)\//;
const SKIP_FILE = /\.(?:test|spec)\.[a-z]+$/;
const HASH = /\.(?:sh|bash|zsh|command|py|rb|pl|ya?ml|mk)$|(?:^|\/)(?:Makefile|Fastfile|Appfile)$/;
const SLASH = /\.(?:mjs|cjs|js|ts|kts|gradle|swift|xcconfig|pbxproj)$/;
const SPEC = /\.ya?ml$/;
const TARGETS = /\.(?:pbxproj|xcconfig)$|(?:^|\/)Package\.swift$/;
const SCRIPT_SKIP = /\.(?:swift|xcconfig|pbxproj)$/;

const cmp = (a, b) => {
  const [x, y] = [a, b].map((v) => v.split('.').map(Number));
  for (let i = 0; i < 3; i++) if ((x[i] ?? 0) !== (y[i] ?? 0)) return (x[i] ?? 0) - (y[i] ?? 0);
  return 0;
};

// The pin: XCODE_PIN and each OS's MIN_, as xcode.sh assigns them.
function readPin(top) {
  const path = join(top, PIN);
  if (!existsSync(path)) throw new Error(`no ${PIN}: kit-install puts it beside this script (devkit templates/xcode.sh)`);
  const vars = {};
  for (const l of readFileSync(path, 'utf8').split(/\r?\n/)) {
    if (!/^(?:XCODE_PIN|MIN_[A-Z]+)=/.test(l)) continue;
    const m = l.match(/^(XCODE_PIN|MIN_[A-Z]+)=(["']?)([^"'\s]*)\2\s*(?:#.*)?$/);
    if (!m) throw new Error(`${PIN}: can't read its line ${l.trim()}`);
    vars[m[1]] = m[3];
  }
  const app = vars.XCODE_PIN?.match(/^(\/Applications\/Xcode[^/]*\.app)\/Contents\/Developer$/)?.[1];
  if (!app) throw new Error(`${PIN} has no XCODE_PIN=/Applications/Xcode….app/Contents/Developer`);
  const min = {};
  for (const [k, v] of Object.entries(vars)) {
    if (!k.startsWith('MIN_') || v === '') continue;
    const os = BY_MIN[k.slice(4)];
    if (!os) throw new Error(`${PIN}: ${k} isn't an OS this check knows (${Object.keys(BY_MIN).map((x) => `MIN_${x}`).join(', ')})`);
    if (!IS_VERSION.test(v)) throw new Error(`${PIN}: ${k}=${v} isn't a version`);
    min[os] = v;
  }
  return { dir: vars.XCODE_PIN, app, min };
}

// Comments blanked, line breaks kept: a # comment (at the start of a line or
// after a space, outside quotes) or a // and /* */ one.
function stripHash(text) {
  return text.split('\n').map((line) => {
    let q = null;
    for (let i = 0; i < line.length; i++) {
      const c = line[i];
      if (q) {
        if (c === '\\' && q === '"') i++;
        else if (c === q) q = null;
      } else if (c === '"' || c === "'") q = c;
      else if (c === '\\') i++;
      else if (c === '#' && (i === 0 || /\s/.test(line[i - 1]))) return line.slice(0, i);
    }
    return line;
  }).join('\n');
}
function stripSlash(text) {
  let out = '';
  let q = null;
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (q) {
      out += c;
      if (c === '\\' && i + 1 < text.length) out += text[++i];
      else if (c === q || (c === '\n' && q !== '`')) q = null;
    } else if (c === '/' && text[i + 1] === '/') {
      while (i + 1 < text.length && text[i + 1] !== '\n') i++;
    } else if (c === '/' && text[i + 1] === '*') {
      const end = text.indexOf('*/', i + 2);
      const stop = end < 0 ? text.length : end + 2;
      out += text.slice(i, stop).replace(/[^\n]/g, ' ');
      i = stop - 1;
    } else {
      if (c === '"' || c === "'" || c === '`') q = c;
      out += c;
    }
  }
  return out;
}

// What a file's exceptions allow; one without a reason, or naming no rule,
// allows nothing and is a finding itself.
const ALLOW = /xcode-pin:\s*(allow-file|allow)\s+([a-z-]+(?:\s*,\s*[a-z-]+)*)(?:\s*:|\s+[—–-]+)\s*\S/g;
function exceptions(raw, path, found) {
  const file = new Set();
  const perLine = raw.map(() => new Set());
  raw.forEach((l, n) => {
    if (/xcode-pin:\s*allow/.test(l) && !l.match(ALLOW)) {
      found.push({ path, n, text: 'no-reason: an exception says which rule and why: # xcode-pin: allow <rule>: <why>' });
    }
    for (const [, kind, names] of l.matchAll(ALLOW)) {
      for (const name of names.split(/\s*,\s*/)) {
        if (!RULES.has(name)) found.push({ path, n, text: `unknown-rule: "${name}" isn't an xcode-pin rule, so this exception allows nothing` });
        else if (kind === 'allow-file') file.add(name);
        else {
          perLine[n].add(name);
          // On a line of its own, it covers the line below too.
          if (n + 1 < raw.length && /^\s*(?:#|\/\/|\/\*)/.test(l)) perLine[n + 1].add(name);
        }
      }
    }
  });
  return (n, rule) => file.has(rule) || perLine[n].has(rule);
}

// A setting's value: a version, or unread. `$(inherited)` takes one set
// elsewhere, which is read there.
function settings(l, n, out) {
  for (const m of l.matchAll(SETTING_RE)) {
    if (m[2] === '$(inherited)') continue;
    out.push(IS_VERSION.test(m[2]) ? { os: BY_SETTING[m[1]], version: m[2], n }
      : { os: null, n, why: `can't read ${m[1]}_DEPLOYMENT_TARGET ${m[2] || '(empty)'} (a variable?)`, fix: 'write the version itself' });
  }
}

// Deployment targets in an XcodeGen spec: options' or a target's
// deploymentTarget (a map of OS to version, or one version beside the
// target's platform), and build settings. [{ os, version, n, from }]: `from`
// is the deploymentTarget line of a map's entry; os null, with `why`, for one
// it can't read.
function specTargets(lines) {
  const out = [];
  const indent = (l) => l.match(/^\s*/)[0].length;
  // The OSes a target names: platform: iOS, platform: [iOS, tvOS], or
  // supportedDestinations beside platform: auto.
  const osOf = (v) => v.replace(/[[\]"']/g, '').split(',').map((x) => BY_NAME[x.trim().toLowerCase()]).filter(Boolean);
  const siblings = (n, at) => {
    const found = {};
    for (const step of [-1, 1]) {
      for (let k = n + step; k >= 0 && k < lines.length; k += step) {
        if (!lines[k].trim()) continue;
        if (indent(lines[k]) < at) break;
        const m = indent(lines[k]) === at && lines[k].match(/^\s*(?:-\s+)?(platform|supportedDestinations)\s*:\s*(.+?)\s*$/);
        if (m) found[m[1]] = m[2];
      }
    }
    const p = found.platform ?? '';
    return p.trim().toLowerCase() === 'auto' || !p ? osOf(found.supportedDestinations ?? '') : osOf(p);
  };
  // One `OS: version` entry of a map.
  const entry = (key, value, n, from) => {
    const os = BY_NAME[key.toLowerCase()];
    if (!os) return;
    const v = value.trim().match(new RegExp(`^["']?${VERSION}["']?$`))?.[1];
    out.push(v ? { os, version: v, n, from } : { os: null, n, from, why: `can't read deploymentTarget ${key}: ${value.trim()}`, fix: 'write the version itself' });
  };
  lines.forEach((l, n) => {
    settings(l, n, out);
    const dt = l.match(/^(\s*)(?:-\s+)?deploymentTarget\s*:\s*(.*?)\s*$/);
    if (!dt) return;
    const at = dt[1].length + (l.trimStart().startsWith('-') ? 2 : 0);
    const rest = dt[2];
    if (rest === '') {
      for (let k = n + 1; k < lines.length; k++) {
        if (!lines[k].trim()) continue;
        if (indent(lines[k]) <= dt[1].length) break;
        const m = lines[k].match(/^\s*["']?([A-Za-z]+)["']?\s*:\s*(.*)$/);
        if (m) entry(m[1], m[2], k, n);
      }
    } else if (rest.startsWith('{')) {
      if (!rest.endsWith('}')) { out.push({ os: null, n, why: `can't read deploymentTarget ${rest} (a map over several lines)`, fix: 'write the map on one line, or as a block' }); return; }
      for (const pair of rest.slice(1, -1).split(',')) {
        const m = pair.match(/^\s*["']?([A-Za-z]+)["']?\s*:\s*(.*)$/);
        if (m) entry(m[1], m[2], n);
      }
    } else {
      const v = rest.match(new RegExp(`^["']?${VERSION}["']?$`))?.[1];
      if (!v) { out.push({ os: null, n, why: `can't read deploymentTarget ${rest} (an alias or a variable?)`, fix: 'write the version itself' }); return; }
      const oses = siblings(n, at);
      if (!oses.length) out.push({ os: null, n, why: `can't tell which OS deploymentTarget ${v} is for (no platform beside it)` });
      for (const os of oses) out.push({ os, version: v, n });
    }
  });
  return out;
}

// In a .pbxproj or .xcconfig, the build settings; in Package.swift, its
// platforms, read across lines.
function fileTargets(path, lines) {
  const out = [];
  if (!path.endsWith('Package.swift')) {
    lines.forEach((l, n) => settings(l, n, out));
    return out;
  }
  const text = lines.join('\n');
  for (const m of text.matchAll(PACKAGE_RE)) {
    out.push({ os: m[1], version: m[4] ?? `${m[2]}.${m[3] ?? 0}`, n: text.slice(0, m.index).split('\n').length - 1 });
  }
  return out;
}

// A script by its name (an extension, or a Makefile's), or one with no
// extension that starts with #!.
const noExt = (path) => !/\.[A-Za-z0-9]+$/.test(path.split('/').pop());
const mayBeScript = (path) => !TARGETS.test(path) && !SCRIPT_SKIP.test(path) && (HASH.test(path) || SLASH.test(path) || noExt(path));
const node = (path, text) => !HASH.test(path) && !SLASH.test(path) && /^#!.*\bnode\b/.test(text);
const strip = (path, text) => (SLASH.test(path) || node(path, text) ? stripSlash(text) : stripHash(text));
// Shell, a Makefile or YAML sources the pin: `. scripts/xcode.sh` or
// `source …/xcode.sh`. Another language names it (it runs a shell that does,
// or reads the pin).
const SHELL = /\.(?:sh|bash|zsh|command)$/;
const MAKE = /\.mk$|(?:^|\/)Makefile$/;
const SOURCES = /(?:^|[\s;&|(:])(?:\.|source)\s+[^;&|\n]*\bxcode\.sh\b/m;

// Which xcodebuild calls in a file the pin covers: (offset, line) => bool.
// A script sources it before the call; a Makefile on the call's recipe line
// (each is its own shell); a workflow in the call's own run, or sets
// DEVELOPER_DIR to the pinned path for the workflow or the call's job.
// Another language names it (it runs a shell that sources it, or reads it).
function coverage(path, text, code, pin) {
  const lines = code.split('\n');
  const starts = [0];
  for (const l of lines) starts.push(starts[starts.length - 1] + l.length + 1);
  if (SPEC.test(path)) {
    const ind = (l) => l.match(/^\s*/)[0].length;
    const jobs = lines.findIndex((l) => /^jobs\s*:/.test(l));
    const jobIndent = jobs < 0 ? -1 : ind(lines.slice(jobs + 1).find((l) => l.trim()) ?? '');
    const jobOf = (n) => {
      if (jobs < 0 || n < jobs) return 'workflow';
      for (let k = n; k > jobs; k--) if (lines[k].trim() && ind(lines[k]) === jobIndent && /^\s*[\w-]+\s*:/.test(lines[k])) return k;
      return 'workflow';
    };
    const set = new Set();
    lines.forEach((l, n) => {
      const m = l.match(/\bDEVELOPER_DIR\s*[:=]\s*["']?([^\s"']+)/);
      if (m && m[1].replace(/\/$/, '') === pin.dir) set.add(jobOf(n));
    });
    return (o, n) => {
      if (set.has('workflow') || set.has(jobOf(n))) return true;
      let k = n;
      while (k > 0 && !/^\s*(?:-\s+)?run\s*:/.test(lines[k])) k--;
      return SOURCES.test(code.slice(starts[k], o));
    };
  }
  if (MAKE.test(path)) return (o, n) => SOURCES.test(code.slice(starts[n], o));
  if (SHELL.test(path) || (noExt(path) && !node(path, text))) {
    const first = SOURCES.exec(code)?.index ?? Infinity;
    return (o) => first < o;
  }
  const named = /\bxcode\.sh\b/.test(code);
  return () => named;
}

function main(args) {
  if (args.length) {
    console.error('usage: scripts/xcode-pin.mjs');
    return 2;
  }
  let top;
  try {
    top = execFileSync('git', ['rev-parse', '--show-toplevel'], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }).trim();
  } catch {
    console.error('xcode-pin: not inside a git checkout');
    return 1;
  }
  let pin;
  try { pin = readPin(top); } catch (e) {
    console.error(`xcode-pin: ${e.message}`);
    return 1;
  }
  let out;
  try {
    out = execFileSync('git', ['-C', top, 'ls-files', '-z', '--cached', '--others', '--exclude-standard'],
      { encoding: 'utf8', maxBuffer: 64 << 20, stdio: ['ignore', 'pipe', 'pipe'] });
  } catch (e) {
    console.error(`xcode-pin: git couldn't list the files: ${String(e.stderr || e.message).trim().split('\n')[0]}`);
    return 1;
  }
  // The pin and this check are the kit's: their own examples aren't the repo's.
  const files = [...new Set(out.split('\0'))].filter((f) => f && f !== PIN && f !== SELF && !SKIP_DIR.test(f) && !VENDORED.test(f) && !SKIP_FILE.test(f)).sort();

  const found = [];
  const targets = [];
  const specAllows = []; // [folder, os] an XcodeGen spec's exception lets through
  let runners = 0;
  const later = [];
  for (const path of files) {
    const spec = SPEC.test(path) && !path.startsWith('.github/');
    if (!spec && !TARGETS.test(path) && !mayBeScript(path)) continue;
    const full = join(top, path);
    let st;
    try { st = statSync(full); } catch { continue; }
    if (!st.isFile() || st.size > 4 << 20) continue;
    const text = readFileSync(full, 'utf8').replace(/\r\n/g, '\n');
    if (text.includes('\0')) continue;
    const script = mayBeScript(path) && (HASH.test(path) || SLASH.test(path) || text.startsWith('#!'));
    const raw = text.split('\n');
    const code = strip(path, text).split('\n');
    const mine = [];
    const allowed = exceptions(raw, path, mine);
    const hit = (n, rule, msg) => { if (!allowed(n, rule)) mine.push({ path, n, text: `${rule}: ${msg}` }); };
    // A target's own line, or the deploymentTarget line of the map it's in.
    const allows = (t, rule) => allowed(t.n, rule) || (t.from !== undefined && allowed(t.from, rule));

    if (spec || TARGETS.test(path)) {
      const ts = spec ? specTargets(code) : fileTargets(path, code);
      for (const t of ts) {
        if (!t.os) {
          if (!allows(t, 'unread')) mine.push({ path, n: t.n, text: `unread: ${t.why}, so it wasn't checked: ${t.fix ?? 'name the OS, as deploymentTarget: { iOS: "27.0" }'}` });
          continue;
        }
        targets.push({ ...t, path });
        const min = pin.min[t.os];
        if (!min || cmp(t.version, min) >= 0) continue;
        if (allows(t, 'below-minimum')) {
          if (spec) specAllows.push([path.includes('/') ? path.slice(0, path.lastIndexOf('/') + 1) : '', t.os]);
          continue;
        }
        if (path.endsWith('.pbxproj')) { later.push({ path, n: t.n, os: t.os, version: t.version, min }); continue; }
        hit(t.n, 'below-minimum', `${t.os} ${t.version} is below the minimum, ${t.os} ${min} (${PIN}): raise it, or say why not`);
      }
    }
    if (script) {
      const yaml = SPEC.test(path);
      const body = code.join('\n');
      const calls = [...body.matchAll(CALL_RE)];
      if (calls.length) {
        runners++;
        const covered = coverage(path, text, body, pin);
        // One finding a file, at its first call the pin doesn't cover, with
        // a count of the rest: one source line usually covers them all.
        const open = [...new Set(calls.filter(({ index }) => !covered(index, body.slice(0, index).split('\n').length - 1))
          .map(({ index }) => body.slice(0, index).split('\n').length - 1))].filter((n) => !allowed(n, 'unpinned'));
        if (open.length) {
          const more = open.length > 1 ? ` (and ${open.length - 1} more below)` : '';
          mine.push({ path, n: open[0], text: `unpinned: runs xcodebuild${more} with whatever Xcode xcode-select names: ${yaml
            ? `set DEVELOPER_DIR to ${pin.dir} for its job, or source ${PIN} in its run`
            : MAKE.test(path) ? `source ${PIN} on its recipe line (. ${PIN} && xcodebuild …)` : `source ${PIN} before it`}` });
        }
      }
      code.forEach((l, n) => {
        for (const [app] of l.matchAll(XCODE_RE)) {
          if (app !== pin.app) hit(n, 'other-xcode', `${app} isn't the pinned Xcode, ${pin.app} (${PIN}): source ${PIN}, or name that one`);
        }
      });
    }
    found.push(...mine);
  }
  // A generated project's target is let through when its spec's exception
  // covers that OS; otherwise it's a finding like any other.
  for (const t of later) {
    if (specAllows.some(([dir, os]) => os === t.os && t.path.startsWith(dir) && /^[^/]+\.xcodeproj\/project\.pbxproj$/.test(t.path.slice(dir.length)))) continue;
    found.push({ path: t.path, n: t.n, text: `below-minimum: ${t.os} ${t.version} is below the minimum, ${t.os} ${t.min} (${PIN}): raise it, or say why not` });
  }

  if (!targets.length && !found.length) {
    console.error('xcode-pin: found no deployment target (an XcodeGen spec, .pbxproj, .xcconfig or Package.swift) to check, so nothing was checked');
    return 1;
  }
  found.sort((a, b) => a.path.localeCompare(b.path) || a.n - b.n);
  for (const f of found) console.log(`${f.path}:${f.n + 1}: ${f.text}`);
  if (found.length) {
    console.log(`xcode-pin: ${found.length} finding${found.length > 1 ? 's' : ''}. Fix each, or say why not:\n` +
      '  # xcode-pin: allow <rule>: <why>   at the end of the line, or on its own line above (// in Swift, JS and xcconfig)');
    return 1;
  }
  const oses = Object.entries(pin.min).map(([os, v]) => `${os} ${v}`).join(', ') || 'none set';
  console.log(`xcode-pin: ok, ${targets.length} deployment target${targets.length === 1 ? '' : 's'} at or above the minimums (${oses}), ` +
    `${runners} script${runners === 1 ? '' : 's'} running xcodebuild, all on ${pin.app}`);
  return 0;
}

// exitCode, not exit(): exit() can cut off output still going down a pipe.
process.exitCode = main(process.argv.slice(2));
