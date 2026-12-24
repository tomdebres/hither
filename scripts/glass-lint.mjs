#!/usr/bin/env node
// glass-lint: fail on iOS and tvOS UI code that paints over, or opts out of,
// Liquid Glass, that won't adapt to the person's settings, or that a tvOS focus
// engine draws wrong. From devkit's
// templates/glass-lint.mjs; the why behind each rule is devkit's
// skills/liquid-glass/SKILL.md.
//   scripts/glass-lint.mjs [path ...]
// Reads the Swift, plist, xcconfig and pbxproj files git knows here (tracked,
// or new and not ignored), or only those under the paths given. Test targets
// (a directory ending in Tests) and vendored code are left out. Comments and
// string contents never match a code rule.
// An exception names its rule and says why, at the end of the line, or on a
// line of its own just above it:
//   // glass-lint: allow fixed-colour: brand claret, matches the icon
// or once for a whole file, anywhere in it:
//   // glass-lint: allow-file fixed-colour: the theme defines the palette
// The tvOS rules apply where the repo builds for tvOS (an XcodeGen project.yml,
// an Xcode project or a Package.swift naming it).
// Exit 0 clean, 1 findings or nothing to read, 2 usage.
import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import { join, resolve } from 'node:path';

const SWIFT_RULES = [
  ['bar-background', /\.toolbarBackground(?:Visibility)?\s*\(/,
    'a custom bar background covers the glass and its scroll edge effect: remove it'],
  ['bar-appearance', /\bUI(?:NavigationBar|TabBar|Toolbar)Appearance\b|\bUI(?:NavigationBar|TabBar|Toolbar)\.appearance\s*\(|\.barTintColor\b/,
    'a custom UIKit bar appearance covers the glass: remove it and let the system draw the bar'],
  ['sheet-background', /\.presentationBackground\s*\(/,
    "a custom sheet background replaces the sheet's glass: remove it"],
  ['fixed-font', /\.system\s*\(\s*size:\s*\d|\bfixedSize:\s*\d|\bUIFont\.(?:systemFont|boldSystemFont|monospacedSystemFont)\s*\(\s*ofSize:\s*\d/,
    'a fixed point size ignores Dynamic Type: use a text style (.body, .headline) or @ScaledMetric'],
  ['fixed-colour', /\b(?:Color|UIColor)\s*\(\s*(?:red|white|hue|displayP3Red|hex)\s*:|\bColor\s*\(\s*\.(?:sRGB|sRGBLinear|displayP3)\b|#colorLiteral\s*\(/,
    "a hard-coded colour won't adapt to dark mode or Increase Contrast: use a semantic colour or an asset-catalogue colour set"],
];
// A button's style swapped by if/else: the branches of one `if` set different
// `.buttonStyle(`s. Found by the branches, not by this pattern alone.
const BLOCK_RULES = [
  ['style-swap', /\.buttonStyle\s*\(/,
    "a different style in each branch makes a different button, so the state change rebuilds it (on tvOS focus falls off it): keep one style and change its tint or words"],
];
// Only in a repo that builds for tvOS.
const TVOS_RULES = [
  ['borderless-shape', /\.buttonStyle\s*\(\s*\.borderless\s*\)/,
    "on tvOS a borderless button's focus shape is its own rounded rectangle, not what it holds: add .buttonBorderShape(.roundedRectangle(radius:)) with a picture's radius, or .capsule or .circle"],
  ['mixed-styles', /\.buttonStyle\s*\(\s*\.bordered(?:Prominent)?\b|\b(?:BorderedButtonStyle|BorderedProminentButtonStyle)\s*\(/,
    "on tvOS 26 and later a bordered button is another size and shape from the system's glass buttons beside it: use .glassProminent or a tinted .glass for the main action"],
];
const GLASS_BUTTON = /\.buttonStyle\s*\(\s*\.glass|\bGlass(?:Prominent)?ButtonStyle\b/;
const TVOS_PROJECT = /(?:^|\/)(?:project\.yml|Package\.swift|project\.pbxproj)$/;
const TVOS_TARGET = /\b(?:platform|supportedDestinations):\s*\[?[^\n\]]*\btvOS\b|\b(?:SDKROOT|SUPPORTED_PLATFORMS)\s*=\s*"?[^;\n]*\bappletv(?:os|simulator)\b|\.tvOS\s*\(/;
// A project file without its comments (YAML's #, Swift's //, the pbxproj's /* */), so a note can't name a platform.
const uncomment = (f, s) => f.endsWith('.yml') ? s.replace(/(^|\s)#.*$/gm, '$1') : s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*$/gm, '');

const STRING_RULES = [
  ['emoji', /\p{Emoji_Presentation}|️/u, 'emoji in UI text: use an SF Symbol (Image(systemName:) or Label)'],
];
const OPT_OUT = ['opt-out', /UIDesignRequiresCompatibility/,
  'UIDesignRequiresCompatibility keeps the pre-Liquid Glass look, and the iOS 27 SDK ignores it: remove it'];
const RULES = new Set([...SWIFT_RULES, ...BLOCK_RULES, ...TVOS_RULES, ...STRING_RULES, OPT_OUT].map(([name]) => name));

const SKIP_DIR = /(?:^|\/)(?:[^/]*Tests|Pods|Carthage|\.build|SourcePackages|DerivedData)\//;
const SKIP_FILE = /Tests?\.swift$/;
const KINDS = /\.(?:swift|plist|xcconfig|pbxproj)$/;

// Two copies of a Swift file, with the same line breaks as the original: `code`
// with comments and string contents blanked, `strs` with only string contents
// kept. Knows nested block comments, multi-line and raw strings, and the code
// inside \( ) interpolation.
function lex(src) {
  const code = [...src];
  const strs = code.map((c) => (c === '\n' ? '\n' : ' '));
  const blank = (i) => { if (code[i] !== '\n') code[i] = ' '; };
  const keep = (i) => { strs[i] = code[i]; blank(i); };
  // `code` is indexed by code point; utf16[i] is where code point i starts in src.
  const utf16 = [0];
  for (const ch of code) utf16.push(utf16[utf16.length - 1] + ch.length);
  const stack = [{ str: false, parens: 0 }];
  let i = 0;
  const at = (s) => src.startsWith(s, utf16[i]);
  while (i < code.length) {
    const top = stack[stack.length - 1];
    const c = code[i];
    if (!top.str) {
      if (at('//')) {
        while (i < code.length && code[i] !== '\n') blank(i++);
      } else if (at('/*')) {
        let depth = 0;
        do {
          if (at('/*')) { depth++; blank(i++); blank(i++); }
          else if (at('*/')) { depth--; blank(i++); blank(i++); }
          else blank(i++);
        } while (depth > 0 && i < code.length);
      } else if (c === '#' || c === '"') {
        let h = 0;
        while (code[i + h] === '#') h++;
        if (code[i + h] !== '"') { i += h || 1; continue; }
        i += h;
        const multi = at('"""');
        i += multi ? 3 : 1;
        stack.push({ str: true, multi, h });
      } else {
        if (c === '(') top.parens++;
        else if (c === ')') {
          if (top.parens === 0 && stack.length > 1) { stack.pop(); i++; continue; }
          top.parens--;
        }
        i++;
      }
    } else {
      const close = (top.multi ? '"""' : '"') + '#'.repeat(top.h);
      const interp = '\\' + '#'.repeat(top.h) + '(';
      if (at(close)) { i += close.length; stack.pop(); }
      else if (at(interp)) { i += interp.length; stack.push({ str: false, parens: 0 }); }
      else if (c === '\n' && !top.multi) stack.pop();
      else if (c === '\\' && at('\\' + '#'.repeat(top.h))) {
        // An escape: \x, or \#x in a #"raw"# string. The escaped character
        // (a quote, say) never closes the string.
        for (let k = 0; k <= top.h; k++) keep(i++);
        if (i < code.length) keep(i++);
      }
      else keep(i++);
    }
  }
  return { code: code.join('').split('\n'), strs: strs.join('').split('\n') };
}

// What the exceptions in a file allow. The reason follows a colon, or a dash
// with a space before it (rule names have dashes of their own). One without a
// reason allows nothing, and is itself a finding.
const ALLOW = /glass-lint:\s*(allow-file|allow)\s+([a-z-]+(?:\s*,\s*[a-z-]+)*)(?:\s*:|\s+[—–-]+)\s*\S/g;
function exceptions(lines, path, found) {
  const file = new Set();
  const perLine = lines.map(() => new Set());
  lines.forEach((l, n) => {
    if (/glass-lint:\s*allow/.test(l) && !l.match(ALLOW)) {
      found.push([n, `${path}:${n + 1}: no-reason: an exception says which rule and why: // glass-lint: allow <rule>: <why>`]);
    }
    for (const [, kind, names] of l.matchAll(ALLOW)) {
      for (const name of names.split(/\s*,\s*/)) {
        if (!RULES.has(name)) found.push([n, `${path}:${n + 1}: unknown-rule: "${name}" isn't a glass-lint rule, so this exception allows nothing`]);
        else if (kind === 'allow-file') file.add(name);
        else {
          perLine[n].add(name);
          // A comment on a line of its own covers the line below; one at the
          // end of a line of code covers only that line.
          if (n + 1 < lines.length && /^\s*(?:\/\/|\/\*|<!--)/.test(l)) perLine[n + 1].add(name);
        }
      }
    }
  });
  return (n, rule) => file.has(rule) || perLine[n].has(rule);
}

// The lines of a statement's modifier chain around line n: the line itself and
// its neighbours that start with a dot, and the line a leading-dot line hangs on.
// Blank lines (a comment, once lexed) inside the chain don't end it.
function chain(code, n) {
  const blank = (k) => k >= 0 && k < code.length && !code[k].trim();
  const dotted = (k) => k >= 0 && k < code.length && /^\s*\./.test(code[k]);
  const up = (k) => { do k--; while (blank(k)); return k; };
  const down = (k) => { do k++; while (blank(k)); return k; };
  let a = n, b = n;
  while (dotted(a) && up(a) >= 0) a = up(a);
  while (dotted(down(b))) b = down(b);
  return code.slice(a, b + 1).join('\n');
}

// Each `if { … } else { … }` whose two branches set different button styles: the
// line of its `else`. The same style in both (a link or a button, both .plain)
// is no swap. Reads the code with comments and strings blanked.
function swaps(code) {
  const text = code.join('\n');
  const lineOf = (i) => text.slice(0, i).split('\n').length - 1;
  const close = (open) => {
    let depth = 0;
    for (let i = open; i < text.length; i++) {
      if (text[i] === '{') depth++;
      else if (text[i] === '}' && --depth === 0) return i;
    }
    return -1;
  };
  const style = new RegExp(BLOCK_RULES[0][1], 'g');
  // The styles a branch sets, in order (a run of one style counts once), each argument whole to its closing bracket.
  const styles = (body) => [...body.matchAll(style)].map((m) => {
    const from = m.index + m[0].length;
    let depth = 1, i = from;
    for (; i < body.length && depth; i++) depth += body[i] === '(' ? 1 : body[i] === ')' ? -1 : 0;
    return body.slice(from, i - 1).replace(/\s+/g, '');
  }).filter((s, n, all) => s !== all[n - 1]).join('\n');
  const out = [];
  for (const m of text.matchAll(/\bif\b[^{};]*\{/g)) {
    const open = m.index + m[0].length - 1;
    const end = close(open);
    if (end < 0) continue;
    const rest = text.slice(end + 1).match(/^\s*else\s*\{/);
    if (!rest) continue;
    const elseOpen = end + 1 + rest[0].length - 1;
    const elseEnd = close(elseOpen);
    if (elseEnd < 0) continue;
    const [a, b] = [styles(text.slice(open, end)), styles(text.slice(elseOpen, elseEnd))];
    if (a && b && a !== b) {
      out.push(lineOf(end + 1 + rest[0].search(/else/)));
    }
  }
  return out;
}

function lint(path, text, repo = {}) {
  const raw = text.split('\n');
  const found = [];
  const allowed = exceptions(raw, path, found);
  const hit = (n, [rule, , msg]) => { if (!allowed(n, rule)) found.push([n, `${path}:${n + 1}: ${rule}: ${msg}`]); };
  if (!path.endsWith('.swift')) {
    raw.forEach((l, n) => { if (OPT_OUT[1].test(l)) hit(n, OPT_OUT); });
  } else {
    const { code, strs } = lex(text);
    code.forEach((l, n) => { for (const r of SWIFT_RULES) if (r[1].test(l)) hit(n, r); });
    for (const n of swaps(code)) hit(n, BLOCK_RULES[0]);
    if (repo.tvos) {
      const [shape, mixed] = TVOS_RULES;
      code.forEach((l, n) => {
        if (shape[1].test(l) && !/\.buttonBorderShape\s*\(/.test(chain(code, n))) hit(n, shape);
        // A prominent bordered button stands out from the system's own (glass) buttons; a plain bordered one only
        // from buttons the code itself made glass.
        if (mixed[1].test(l) && (repo.glass || /Prominent/.test(l.match(mixed[1])[0]))) hit(n, mixed);
      });
    }
    strs.forEach((l, n) => { for (const r of STRING_RULES) if (r[1].test(l)) hit(n, r); });
  }
  return found.sort((a, b) => a[0] - b[0]).map(([, line]) => line);
}

function main(args) {
  if (args.some((a) => a.startsWith('-'))) {
    console.error('usage: glass-lint.mjs [path ...]');
    return 2;
  }
  let top;
  try {
    top = execFileSync('git', ['rev-parse', '--show-toplevel'], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }).trim();
  } catch {
    console.error('glass-lint: not inside a git checkout');
    return 1;
  }
  let out;
  try {
    out = execFileSync('git', ['-C', top, 'ls-files', '-z', '--cached', '--others', '--exclude-standard', '--',
      ...args.map((a) => resolve(a))], { encoding: 'utf8', maxBuffer: 64 << 20, stdio: ['ignore', 'pipe', 'pipe'] });
  } catch (e) {
    console.error(`glass-lint: git couldn't list the files: ${String(e.stderr || e.message).trim().split('\n')[0]}`);
    return 1;
  }
  const files = [...new Set(out.split('\0'))]
    .filter((f) => KINDS.test(f) && !SKIP_DIR.test(f) && !SKIP_FILE.test(f) && existsSync(join(top, f)))
    .sort();
  if (!files.some((f) => f.endsWith('.swift'))) {
    console.error(`glass-lint: no Swift files to read${args.length ? ` under ${args.join(' ')}` : ''}, so nothing was checked`);
    return 1;
  }
  const text = Object.fromEntries(files.map((f) => [f, readFileSync(join(top, f), 'utf8')]));
  // Whether the repo builds for tvOS, from the whole repo even when paths narrow what is read.
  const all = args.length ? execFileSync('git', ['-C', top, 'ls-files', '-z', '--cached', '--others', '--exclude-standard'],
    { encoding: 'utf8', maxBuffer: 64 << 20, stdio: ['ignore', 'pipe', 'pipe'] }) : out;
  const projects = [...new Set(all.split('\0'))].filter((f) => TVOS_PROJECT.test(f) && !SKIP_DIR.test(f) && existsSync(join(top, f)));
  const tvos = projects.some((f) => TVOS_TARGET.test(uncomment(f, text[f] ?? readFileSync(join(top, f), 'utf8'))));
  // Glass anywhere in the repo, too, so linting one file finds what a full run does.
  const swift = !tvos ? [] : !args.length ? files.filter((f) => f.endsWith('.swift')) : [...new Set(all.split('\0'))]
    .filter((f) => f.endsWith('.swift') && !SKIP_DIR.test(f) && !SKIP_FILE.test(f) && existsSync(join(top, f)));
  const glass = swift.some((f) => GLASS_BUTTON.test(lex(text[f] ?? readFileSync(join(top, f), 'utf8')).code.join('\n')));
  const repo = { tvos, glass };
  const found = files.flatMap((f) => lint(f, text[f], repo));
  for (const f of found) console.log(f);
  if (found.length) {
    console.log(`glass-lint: ${found.length} finding${found.length > 1 ? 's' : ''} (${files.length} files read). Fix each, or say why not:\n` +
      '  // glass-lint: allow <rule>: <why>   at the end of the line, or on its own line above (devkit skills/liquid-glass)');
    return 1;
  }
  console.log(`glass-lint: ok, ${files.length} files`);
  return 0;
}

// exitCode, not exit(): exit() can cut off output still going down a pipe.
process.exitCode = main(process.argv.slice(2));
