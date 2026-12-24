// Compares the Java port with the web version on the sandbox's real library: every chart's level and category,
// every ceiling, and what gets picked for every track, level and theme. Run build.js and sandbox.js first.
// The one intended difference: the port does not call a chart gachi for chords at a high BPM, only for jacks.
const { execFileSync } = require('child_process');
const esbuild = require('esbuild');
const fs = require('fs');
const path = require('path');
const initSqlJs = require('sql.js');

const root = path.join(__dirname, '..');
const web = path.join(root, '..', 'web');
const out = path.join(root, 'build', 'crosscheck');
const beatorajaJar = process.env.BEATORAJA_JAR || 'C:\\beatoraja\\beatoraja.jar';
const songDb = path.join(root, 'sandbox', 'songdata.db');
const scoreDb = path.join(root, 'sandbox', 'player', 'player1', 'score.db');
const PRIORITY = [['gachi', ['ウーデオシ小学校難易度表', 'Gachimijoy']], ['delay', ['ディレイjoy', 'Delay小学校難易度表']]];

function runJava() {
  const jar = path.join(root, 'build', 'release', 'bms-training-tool', 'bms-training-tool.jar');
  const result = path.join(out, 'java.tsv');
  const classpath = (extra) => [beatorajaJar, jar, ...extra].join(path.delimiter);
  execFileSync('javac', ['--release', '17', '-encoding', 'UTF-8', '-cp', classpath([]), '-d', out, path.join(root, 'test', 'CrossCheck.java')], { stdio: 'inherit' });
  execFileSync('java', ['-cp', classpath([out]), 'bmstrainingtool.CrossCheck', songDb, scoreDb, result], { stdio: 'inherit' });
  return fs.readFileSync(result, 'utf8').trimEnd().split(/\r?\n/);
}

async function runWeb() {
  const bundle = path.join(out, 'web.js');
  const from = (m) => JSON.stringify(path.join(web, 'src', m));
  esbuild.buildSync({
    stdin: { contents: `export * from ${from('recommend/categoryEngine.ts')}; export * from ${from('recommend/clearCeiling.ts')}; export * from ${from('analysis/analyzeSongWeb.ts')}; export { DifficultyTables } from ${from('tables/tablesWeb.ts')}; export { joinSongsWithScores } from ${from('beatoraja/dbWeb.ts')};`, resolveDir: web, loader: 'ts' },
    bundle: true, platform: 'node', format: 'cjs', outfile: bundle, external: ['sql.js'],
  });
  const snapshot = JSON.parse(fs.readFileSync(path.join(web, 'public', 'tables-snapshot.json'), 'utf8'));
  globalThis.fetch = async () => ({ ok: true, json: async () => snapshot });
  const w = require(bundle);
  // init() indexes the tables before it touches IndexedDB, which Node does not have.
  const tables = await w.DifficultyTables.load();

  const SQL = await initSqlJs();
  const rows = (file, sql) => {
    const db = new SQL.Database(fs.readFileSync(file));
    const [{ columns, values }] = db.exec(sql);
    return values.map((v) => Object.fromEntries(columns.map((c, i) => [c, v[i]])));
  };
  const scores = new Map(rows(scoreDb, 'SELECT sha256, clear, playcount FROM score').map((s) => [s.sha256, s]));
  const songs = w.joinSongsWithScores(rows(songDb, 'SELECT sha256, md5, title, path FROM song WHERE sha256 IS NOT NULL AND notes > 0 AND mode = 7'), scores)
    .map((s) => ({ ...s, matches: tables.lookup(s.md5, s.sha256) })).filter((s) => s.matches.length > 0);

  const lines = [];
  const forced = new Map();
  const suggested = new Map();
  const shown = new Set();
  const candidates = [];
  const moved = [];
  for (const song of songs) {
    if (!fs.existsSync(song.path)) continue;
    const analysis = w.analyzeSongBytes(fs.readFileSync(song.path), song.sha256);
    if (analysis.category === 'gachi' && analysis.jackRatio < 0.15) {
      analysis.category = 'highspeed';
      moved.push(song);
    }
    const hit = PRIORITY.find(([, names]) => song.matches.some((m) => names.includes(m.tableName)));
    if (hit) forced.set(song.sha256, hit[0]);
    const levels = w.TRACKS.map((t) => { const l = w.trackLevelOf(song.matches, t); return l === null ? '-' : w.formatLevelForTrack(t, l); });
    lines.push(['chart', song.sha256, analysis.bpm, analysis.category, hit ? hit[0] : '-', ...levels].join('\t'));
    candidates.push({ song, analysis });
    suggested.set(song.sha256, parseInt(song.sha256.slice(0, 2), 16) % 3);
    if (parseInt(song.sha256.slice(2, 4), 16) % 4 === 0) shown.add(song.title);
  }
  console.log(`no longer gachi: ${moved.length} charts, ${moved.filter((s) => forced.get(s.sha256) === 'gachi').length} of them still gachi by table`);
  moved.slice(0, 8).forEach((s) => console.log('  ', s.title));
  w.TRACKS.forEach((track, t) => {
    const samples = songs.map((s) => ({ level: w.trackLevelOf(s.matches, track), playcount: s.playcount, clear: s.clear })).filter((s) => s.level !== null);
    const ceiling = w.computeClearCeiling(samples);
    lines.push(['ceiling', t, ceiling].map(String).join('\t'));
    const [min, max] = w.levelRangeForTrack(track);
    for (let level = min; level <= max; level++) {
      for (let amount = 1; amount <= 3; amount++) {
        lines.push(['next', t, level, amount, w.decideAutoLevel(level, ceiling, amount, (n) => w.clampLevelForTrack(track, n))].join('\t'));
      }
      const atLevel = candidates.filter((c) => w.trackLevelOf(c.song.matches, track) === level);
      for (const theme of w.themeOptionsForTrack(track)) {
        const picks = w.pickByTheme(atLevel, theme, forced, suggested, shown)
          .map(({ song: s, analysis }) => [forced.has(s.sha256), suggested.get(s.sha256), s.clear, s.playcount, analysis.category].join(','));
        lines.push(['pick', t, level, theme, ...picks].join('\t'));
      }
    }
  });
  return lines;
}

// Java prints 150 as 150.0 and as a float; compare the numbers instead of the text.
const normalize = (line) => {
  const c = line.split('\t');
  if (c[0] === 'chart') c[2] = Math.fround(Number(c[2]));
  // おまかせ orders by need alone, so which category or reference table a tied chart has is random.
  if (c[0] === 'pick' && c[3] === 'omakase') return c.map((v, i) => (i < 4 ? v : v.split(',').slice(1, 4).join(','))).join('\t');
  return c.join('\t');
};

(async () => {
  fs.mkdirSync(out, { recursive: true });
  const java = runJava().map(normalize).sort();
  const js = (await runWeb()).map(normalize).sort();
  const inJava = new Set(java);
  const inJs = new Set(js);
  const count = (kind) => js.filter((l) => l.startsWith(`${kind}\t`)).length;
  console.log(`web: ${count('chart')} charts, ${count('ceiling')} ceilings, ${count('next')} level steps, ${count('pick')} pick lists`);
  console.log(`filled pick lists: ${js.filter((l) => l.startsWith('pick\t') && l.split('\t').length > 4).length}`);
  console.log(js.filter((l) => l.startsWith('ceiling')).join(' | '));
  const onlyJava = java.filter((l) => !inJs.has(l));
  const onlyJs = js.filter((l) => !inJava.has(l));
  onlyJava.slice(0, 10).forEach((l) => console.log('java only:', l));
  onlyJs.slice(0, 10).forEach((l) => console.log('web only: ', l));
  const same = java.length === js.length && onlyJava.length === 0 && onlyJs.length === 0;
  console.log(same ? 'SAME' : `DIFFERENT (java ${onlyJava.length}, web ${onlyJs.length})`);
  process.exitCode = same ? 0 : 1;
})();
