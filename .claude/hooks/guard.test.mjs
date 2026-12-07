import { execFileSync, spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { after, before, describe, test } from 'node:test';
import assert from 'node:assert/strict';

const GUARD = path.join(import.meta.dirname, 'guard.mjs');
const MIGRATIONS = 'src/main/resources/db/migration';
let repo;

before(() => {
  repo = mkdtempSync(path.join(tmpdir(), 'guard-test-'));
  const git = (...args) => execFileSync('git', args, { cwd: repo, stdio: 'ignore' });
  git('init', '-q', '-b', 'main');
  mkdirSync(path.join(repo, MIGRATIONS), { recursive: true });
  writeFileSync(path.join(repo, MIGRATIONS, 'V1__init.sql'), 'select 1;');
  writeFileSync(path.join(repo, MIGRATIONS, 'V2__seed.sql.conf'), 'executeInTransaction=false');
  git('add', '.');
  git('-c', 'user.name=t', '-c', 'user.email=t@t', 'commit', '-q', '-m', 'init');
  git('update-ref', 'refs/remotes/origin/main', 'HEAD');
  git('switch', '-q', '-c', 'feat/x');
});

after(() => rmSync(repo, { recursive: true, force: true }));

function decide(tool, toolInput, branch = 'feat/x') {
  execFileSync('git', ['switch', '-q', branch], { cwd: repo });
  const run = spawnSync(process.execPath, [GUARD], {
    input: JSON.stringify({ tool_name: tool, tool_input: toolInput, cwd: repo }),
    env: { ...process.env, CLAUDE_PROJECT_DIR: repo },
    encoding: 'utf8',
  });
  assert.equal(run.status, 0, run.stderr);
  return run.stdout ? JSON.parse(run.stdout).hookSpecificOutput.permissionDecision : 'allow';
}

const bash = (command, branch) => decide('Bash', { command }, branch);
const migration = (tool, name) => decide(tool, { file_path: path.join(repo, MIGRATIONS, name) });

describe('secrets', () => {
  for (const command of [
    'cat src/main/resources/application-local.yaml',
    'type src\\main\\resources\\application-prod.yml',
    'Get-Content src/main/resources/firebase-adminsdk.json',
    'cat .env',
    'cat .env.local',
    'grep KEY ./.env.production',
  ]) test(`denies: ${command}`, () => assert.equal(bash(command), 'deny'));

  for (const command of ['cat .env.example', 'node -e "console.log(process.env.HOME)"', 'cat application.yaml', 'echo $env:PATH']) {
    test(`allows: ${command}`, () => assert.equal(bash(command), 'allow'));
  }

  test('denies Grep on a secret path', () => {
    assert.equal(decide('Grep', { pattern: 'x', path: 'src/main/resources/firebase-adminsdk.json' }), 'deny');
  });
});

describe('git on main', () => {
  test('denies commit on main', () => assert.equal(bash('git add . && git commit -m x', 'main'), 'deny'));
  test('denies push on main', () => assert.equal(bash('git push', 'main'), 'deny'));
  test('denies pushing to main from a feature branch', () => assert.equal(bash('git push origin HEAD:main'), 'deny'));
  test('allows commit on a feature branch', () => assert.equal(bash('git commit -m "fix(x): y"'), 'allow'));
  test('allows push of a feature branch', () => assert.equal(bash('git push -u origin feat/x'), 'allow'));
  test('does not treat git log --grep commit as a commit', () => assert.equal(bash('git log --grep commit', 'main'), 'allow'));
  test('checks the repo given by -C', () => assert.equal(bash(`git -C "${repo}" commit -m x`, 'main'), 'deny'));
});

describe('flyway migrations', () => {
  test('denies editing a merged migration', () => assert.equal(migration('Edit', 'V1__init.sql'), 'deny'));
  test('denies editing a merged .sql.conf', () => assert.equal(migration('Edit', 'V2__seed.sql.conf'), 'deny'));
  test('denies a version that is already taken', () => assert.equal(migration('Write', 'V1__other.sql'), 'deny'));
  test('denies a malformed name', () => assert.equal(migration('Write', 'add_column.sql'), 'deny'));
  test('allows the next version', () => assert.equal(migration('Write', 'V3__add_column.sql'), 'allow'));
  test('allows a .sql.conf for a new migration', () => assert.equal(migration('Write', 'V3__add_column.sql.conf'), 'allow'));
  test('allows editing ordinary code', () => assert.equal(decide('Edit', { file_path: path.join(repo, 'src/main/java/A.java') }), 'allow'));
});
