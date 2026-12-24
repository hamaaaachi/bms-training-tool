// Builds the tool and packs the ZIP that players download: plugin/build/BMS-Training-Tool-<version>.zip.
const { execFileSync } = require('child_process');
const fs = require('fs');
const path = require('path');

const root = path.join(__dirname, '..');
const version = fs.readFileSync(path.join(root, 'VERSION'), 'utf8').trim();
const files = path.join(root, 'build', 'package');
const zip = path.join(root, 'build', `BMS-Training-Tool-${version}.zip`);

execFileSync('node', [path.join(__dirname, 'build.js')], { stdio: 'inherit' });
fs.rmSync(files, { recursive: true, force: true });
fs.rmSync(zip, { force: true });
fs.cpSync(path.join(root, 'build', 'release'), files, { recursive: true });
fs.copyFileSync(path.join(root, '..', 'LICENSE'), path.join(files, 'bms-training-tool', 'LICENSE.txt'));
for (const name of ['README_BMS-Training-Tool.txt', 'start-with-training-tool.bat']) {
  const text = fs.readFileSync(path.join(root, 'package', name), 'utf8').replace(/\r?\n/g, '\r\n');
  // Older Notepad versions need the mark to recognize UTF-8; cmd.exe would choke on it.
  fs.writeFileSync(path.join(files, name), name.endsWith('.txt') ? `\uFEFF${text}` : text);
}
execFileSync('jar', ['--create', '--no-manifest', '--file', zip, '-C', files, '.']);
execFileSync('jar', ['--list', '--file', zip], { stdio: 'inherit' });
console.log(`packed ${zip}`);
