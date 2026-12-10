// PreToolUse: enforces CLAUDE.md rules that must not depend on the model remembering them.
// A guardrail against mistakes, not a security boundary: shell globs or indirection can bypass it.
import { execFileSync } from 'node:child_process';
import { existsSync, readdirSync } from 'node:fs';
import path from 'node:path';

const SECRET_PATTERNS = [
  /firebase-adminsdk\.json/i,
  /application-(local|prod)\.ya?ml/i,
  /(^|[\s"'`/\\=<>|;(:])\.env(\.(?!example\b)[\w.-]+)?(?=$|[\s"'`;|)&>,])/,
];
const PROTECTED_BRANCHES = new Set(['main', 'master']);
const MIGRATION_DIR = 'src/main/resources/db/migration';
// `git [-C dir | -c key=val]... <commit|push> ...`; group 1 is the -C dir if any.
const GIT_WRITE = /\bgit((?:\s+-[Cc]\s+(?:"[^"]*"|'[^']*'|\S+))*)\s+(commit|push)\b([^|;&\n]*)/g;

const input = JSON.parse(await readStdin());
const projectDir = process.env.CLAUDE_PROJECT_DIR || input.cwd || process.cwd();
const tool = input.tool_name;
const args = input.tool_input || {};

if (tool === 'Bash' || tool === 'PowerShell') checkShell(String(args.command || ''));
if (['Edit', 'Write', 'MultiEdit', 'Grep'].includes(tool)) checkPath(String(args.file_path || args.path || ''), tool);
if (['Edit', 'Write', 'MultiEdit'].includes(tool)) checkMigration(String(args.file_path || ''), tool);
process.exit(0);

function checkShell(command) {
  if (SECRET_PATTERNS.some((p) => p.test(command))) {
    deny('Lệnh chạm vào file bí mật (firebase-adminsdk.json, application-local/prod.yaml, .env*). CLAUDE.md cấm đọc/in/commit các file này; hãy hỏi người dùng nếu thật sự cần giá trị cấu hình.');
  }
  for (const [, options, subcommand, rest] of command.matchAll(GIT_WRITE)) {
    const dirOption = /-C\s+("[^"]*"|'[^']*'|\S+)/.exec(options)?.[1]?.replace(/^["']|["']$/g, '');
    const repoDir = path.resolve(input.cwd || projectDir, dirOption || '.');
    const branch = git(['branch', '--show-current'], repoDir);
    if (PROTECTED_BRANCHES.has(branch)) {
      deny(`Đang ở nhánh ${branch}. Không ${subcommand} trực tiếp trên ${branch}: tạo nhánh feat/<tên> hoặc fix/<tên> từ origin/main (git switch --no-track -c <nhánh>; thay đổi chưa commit sẽ đi theo).`);
    }
    if (subcommand === 'push' && /(\s|:)(main|master)(\s|$)/.test(rest)) {
      deny('Không push lên main; main chỉ nhận merge qua PR khi CI xanh.');
    }
  }
}

function checkPath(filePath, toolName) {
  if (filePath && SECRET_PATTERNS.some((p) => p.test(filePath.replace(/\\/g, '/')))) {
    deny(`${toolName} vào file bí mật bị chặn (xem mục "Bí mật" trong CLAUDE.md).`);
  }
}

function checkMigration(filePath, toolName) {
  const rel = path.relative(projectDir, path.resolve(projectDir, filePath)).replace(/\\/g, '/');
  if (!rel.startsWith(MIGRATION_DIR + '/')) return;

  const fileName = path.basename(rel);
  if (git(['cat-file', '-e', `origin/main:${rel}`], projectDir, true) !== null) {
    deny(`${fileName} đã có trên origin/main: không sửa migration đã merge. Tạo migration mới với version V${nextVersion()} (skill flyway-migration).`);
  }
  if (toolName !== 'Write' || !fileName.endsWith('.sql') || existsSync(path.join(projectDir, rel))) return;

  const version = /^V(\d+)__\w+\.sql$/.exec(fileName)?.[1];
  if (!version) deny(`Tên migration phải dạng V<số>__<snake_case>.sql; version kế tiếp là V${nextVersion()}.`);
  if (sqlVersions().has(Number(version))) {
    deny(`Version V${version} đã có (local hoặc origin/main); dùng V${nextVersion()}. Nếu vừa có người merge, chạy git fetch rồi kiểm tra lại.`);
  }
}

function sqlVersions() {
  const dir = path.join(projectDir, MIGRATION_DIR);
  const local = existsSync(dir) ? readdirSync(dir) : [];
  const remote = git(['ls-tree', '--name-only', `origin/main:${MIGRATION_DIR}`], projectDir).split('\n');
  return new Set([...local, ...remote]
    .map((f) => Number(/^V(\d+)__.*\.sql$/.exec(f)?.[1]))
    .filter(Number.isFinite));
}

function nextVersion() {
  return Math.max(0, ...sqlVersions()) + 1;
}

function git(gitArgs, cwd, quiet = false) {
  try {
    return execFileSync('git', gitArgs, { cwd, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim();
  } catch {
    return quiet ? null : '';
  }
}

function deny(reason) {
  process.stdout.write(JSON.stringify({
    hookSpecificOutput: { hookEventName: 'PreToolUse', permissionDecision: 'deny', permissionDecisionReason: reason },
  }));
  process.exit(0);
}

async function readStdin() {
  let data = '';
  for await (const chunk of process.stdin) data += chunk;
  return data || '{}';
}
