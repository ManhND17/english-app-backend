// SessionStart: stdout is injected as context so Claude knows the branch state before touching code.
import { execFileSync } from 'node:child_process';
import { existsSync, readdirSync } from 'node:fs';
import path from 'node:path';

const projectDir = process.env.CLAUDE_PROJECT_DIR || process.cwd();
const branch = git(['branch', '--show-current']) || '(detached HEAD)';
const dirty = git(['status', '--porcelain']).split('\n').filter(Boolean).length;
const behind = git(['rev-list', '--count', 'HEAD..origin/main']);

const lines = [`[harness] english-app-backend · nhánh ${branch} · ${dirty} file chưa commit · sau origin/main ${behind || '?'} commit (theo lần fetch gần nhất)`];
if (branch === 'main' || branch === 'master') {
  lines.push('Đang ở main: trước khi sửa code, tạo nhánh: git fetch origin && git switch --no-track -c feat/<tên>|fix/<tên> origin/main.');
}

const migrationDir = 'src/main/resources/db/migration';
const local = existsSync(path.join(projectDir, migrationDir)) ? readdirSync(path.join(projectDir, migrationDir)) : [];
const remote = git(['ls-tree', '--name-only', `origin/main:${migrationDir}`]).split('\n');
const versions = [...local, ...remote].map((f) => Number(/^V(\d+)__.*\.sql$/.exec(f)?.[1])).filter(Number.isFinite);
if (versions.length) lines.push(`Flyway: version kế tiếp V${Math.max(...versions) + 1} (local + origin/main).`);
lines.push('Hook đang bật: chặn file bí mật, chặn commit/push trên main, chặn sửa migration đã merge, tự chạy ./mvnw -q compile khi kết thúc lượt nếu lượt đó đổi src/.');
process.stdout.write(lines.join('\n') + '\n');

function git(args) {
  try {
    return execFileSync('git', args, { cwd: projectDir, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim();
  } catch {
    return '';
  }
}
