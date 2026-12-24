// Runs test/SessionCheck.java on the sandbox's real library. Run build.js and sandbox.js first.
const { execFileSync } = require('child_process');
const fs = require('fs');
const path = require('path');

const root = path.join(__dirname, '..');
const out = path.join(root, 'build', 'sessioncheck');
const jar = path.join(root, 'build', 'release', 'bms-training-tool', 'bms-training-tool.jar');
const classpath = [process.env.BEATORAJA_JAR || 'C:\\beatoraja\\beatoraja.jar', jar, out].join(path.delimiter);
fs.rmSync(out, { recursive: true, force: true });
fs.mkdirSync(out, { recursive: true });
execFileSync('javac', ['--release', '17', '-encoding', 'UTF-8', '-cp', classpath, '-d', out, path.join(root, 'test', 'SessionCheck.java')], { stdio: 'inherit' });
execFileSync('java', ['-cp', classpath, 'bmstrainingtool.SessionCheck', path.join(root, 'sandbox', 'songdata.db'),
  path.join(root, 'sandbox', 'player', 'player1', 'score.db'), path.join(out, 'data')], { stdio: 'inherit' });
