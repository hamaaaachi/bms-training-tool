// Creates plugin/sandbox: a separate beatoraja working folder for trying the tool with the real library.
// The real install is only read: databases are copied, and songs are opened where they are.
// The tool built by build.js is installed in it. No IR is configured, so no scores leave the machine.
const fs = require('fs');
const path = require('path');
const initSqlJs = require('sql.js');

const source = process.env.BEATORAJA_DIR || 'C:\\beatoraja';
const target = path.join(__dirname, '..', 'sandbox');

async function main() {
  if (fs.existsSync(target)) {
    throw new Error(`${target} already exists; delete it first to start over`);
  }
  const entries = [
    'beatoraja.exe', 'beatoraja.jar', 'jre',
    'songdata.db', 'songinfo.db', 'jportaudio_x64.dll', 'portaudio_x64.dll',
    'natives', 'font', 'folder', 'random', 'table', 'defaultsound', 'skin/default', 'skin/ModernChic',
    ...['score.db', 'scorelog.db', 'scoredatalog.db'].map((f) => `player/player1/${f}`),
  ];
  for (const entry of entries) {
    fs.cpSync(path.join(source, entry), path.join(target, entry), { recursive: true });
  }
  for (const dir of ['ir', 'bgm', 'sound', 'course', 'favorite']) {
    fs.mkdirSync(path.join(target, dir), { recursive: true });
  }

  fs.cpSync(path.join(__dirname, '..', 'build', 'release'), target, { recursive: true });

  const SQL = await initSqlJs();
  const songDb = path.join(target, 'songdata.db');
  const db = new SQL.Database(fs.readFileSync(songDb));
  db.run("UPDATE song SET path = ? || path WHERE path NOT LIKE '_:%'", [source + path.sep]);
  fs.writeFileSync(songDb, db.export());

  const readJson = (f) => JSON.parse(fs.readFileSync(path.join(source, f), 'utf8'));
  const writeJson = (f, value) => fs.writeFileSync(path.join(target, f), JSON.stringify(value, null, 1));

  const config = readJson('config_sys.json');
  Object.assign(config, {
    playername: 'player1', displaymode: 'WINDOW', resolution: 'HD', bmsroot: [],
    tableURL: [], updatesong: false, enableIpfs: false, useDiscordRPC: false, useObsWs: false, webhookOption: 0, webhookUrl: [],
  });
  config.audio.driver = 'OpenAL';
  config.audio.driverName = '';
  writeJson('config_sys.json', config);

  const player = readJson('player/player1/config_player.json');
  // Fall back to beatoraja's own default skins (ModernChic and default).
  delete player.skin;
  delete player.skinHistory;
  player.irconfig = [];
  // Z S X D C F V, Shift/Ctrl as the turntable, Q = START, W = SELECT (libGDX key codes).
  Object.assign(player.mode7.keyboard, { keys: [54, 47, 52, 32, 31, 34, 50, 59, 129], start: 45, select: 51 });
  writeJson('player/player1/config_player.json', player);
  console.log(`created ${target}`);
}

main().catch((e) => { console.error(e.message); process.exitCode = 1; });
