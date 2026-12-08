// PostToolUse (Write|Edit): corre ESLint sobre el archivo de frontend recién editado.
// Si hay errores, sale con código 2 para que Claude los vea y los corrija.
// Cualquier otro caso (archivo fuera de frontend, extensión no JS/TS, ESLint ausente) no bloquea.
import { spawnSync } from 'node:child_process';
import path from 'node:path';
import fs from 'node:fs';

let raw = '';
for await (const chunk of process.stdin) raw += chunk;

let filePath;
try {
  const input = JSON.parse(raw || '{}');
  filePath = input.tool_input?.file_path ?? input.tool_response?.filePath;
} catch {
  process.exit(0);
}
if (!filePath || !/\.(jsx?|tsx?)$/i.test(filePath)) process.exit(0);

const projectDir = process.env.CLAUDE_PROJECT_DIR || process.cwd();
const frontendDir = path.resolve(projectDir, 'frontend');
const abs = path.resolve(filePath);
const rel = path.relative(frontendDir, abs);
if (rel.startsWith('..') || path.isAbsolute(rel) || rel.split(path.sep).includes('node_modules')) process.exit(0);

const eslintBin = path.join(frontendDir, 'node_modules', 'eslint', 'bin', 'eslint.js');
if (!fs.existsSync(eslintBin)) process.exit(0); // sin `npm ci` no hay ESLint: no bloquear

// --no-warn-ignored: hoy la config solo cubre .ts/.tsx; los .jsx se saltean en silencio.
const result = spawnSync(process.execPath, [eslintBin, '--no-warn-ignored', rel], {
  cwd: frontendDir,
  encoding: 'utf8',
  timeout: 50_000,
});

if (result.status === 1) {
  process.stderr.write(`ESLint encontró problemas en ${rel}:\n${result.stdout}${result.stderr}`);
  process.exit(2);
}
process.exit(0);
