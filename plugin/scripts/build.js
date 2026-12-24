// Builds plugin/build/release/, the files that go next to beatoraja.jar.
// Needs a JDK 17 or later and the beatoraja.jar of 0.9.0 (BEATORAJA_JAR).
const { execFileSync } = require('child_process');
const fs = require('fs');
const path = require('path');

const root = path.join(__dirname, '..');
const beatorajaJar = process.env.BEATORAJA_JAR || 'C:\\beatoraja\\beatoraja.jar';
const out = path.join(root, 'build');
const classes = path.join(out, 'classes');
const release = path.join(out, 'release');
const jar = path.join(release, 'bms-training-tool', 'bms-training-tool.jar');

const version = fs.readFileSync(path.join(root, 'VERSION'), 'utf8').trim();

const run = (cmd, args) => execFileSync(cmd, args, { stdio: 'inherit' });
const sources = fs.readdirSync(path.join(root, 'src'), { recursive: true })
  .filter((f) => f.endsWith('.java')).map((f) => path.join(root, 'src', f));

fs.rmSync(classes, { recursive: true, force: true });
fs.mkdirSync(path.dirname(jar), { recursive: true });
run('javac', ['--release', '17', '-Xlint:all', '-encoding', 'UTF-8', '-cp', beatorajaJar, '-d', classes, ...sources]);
fs.copyFileSync(path.join(root, '..', 'web', 'public', 'tables-snapshot.json'), path.join(classes, 'tables-snapshot.json'));
const manifest = path.join(out, 'manifest.txt');
fs.writeFileSync(manifest, `Premain-Class: bmstrainingtool.Agent\nImplementation-Version: ${version}\n`);
run('jar', ['--create', '--file', jar, '--manifest', manifest, '-C', classes, '.']);
// beatoraja.exe (launch4j) reads extra JVM options from this file.
fs.writeFileSync(path.join(release, 'beatoraja.l4j.ini'), '-javaagent:bms-training-tool/bms-training-tool.jar\r\n');
console.log(`built ${release}`);
