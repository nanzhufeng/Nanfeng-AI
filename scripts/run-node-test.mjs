#!/usr/bin/env node
import { execFile, spawn } from 'node:child_process';
import { once } from 'node:events';
import { closeSync, mkdirSync, openSync, writeSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseArgs, promisify } from 'node:util';
import { setTimeout as delay } from 'node:timers/promises';

const MiB = 1024 ** 2;
const defaultMemoryMiB = 3072;
const defaultTimeoutMs = 120_000;
const endOfOptions = process.argv.indexOf('--', 2);
const nodeArgs = endOfOptions === -1 ? [] : process.argv.slice(endOfOptions + 1);
const { values } = parseArgs({
  args: process.argv.slice(2, endOfOptions === -1 ? undefined : endOfOptions),
  options: { 'memory-mib': { type: 'string' }, 'timeout-ms': { type: 'string' } },
});
const memoryMiB = Number(values['memory-mib'] ?? defaultMemoryMiB);
const timeoutMs = Number(values['timeout-ms'] ?? defaultTimeoutMs);

if (!nodeArgs.length || !Number.isSafeInteger(memoryMiB) || memoryMiB < 64 ||
    memoryMiB > defaultMemoryMiB || !Number.isSafeInteger(timeoutMs) || timeoutMs < 1) {
  console.error('Usage: run-node-test.mjs [--memory-mib 64..3072] [--timeout-ms 120000] -- NODE_ARGS');
  process.exit(2);
}

const exec = promisify(execFile);
const isWindows = process.platform === 'win32';
const pollMs = isWindows ? 1000 : 350;
const logDir = fileURLToPath(new URL('../.runtime/node-test-logs/', import.meta.url));
mkdirSync(logDir, { recursive: true, mode: 0o700 });
const name = new Date().toISOString().replace(/[:.]/g, '-') + '-' + process.pid;
const logfile = join(logDir, name + '.log');
const log = openSync(logfile, 'wx', 0o600);
const outputLimit = 2 * MiB;
let outputBytes = 0;
let truncated = false;

function note(message) {
  const line = `[node-test] ${message}\n`;
  writeSync(log, line);
  process.stderr.write(line);
}

function relay(stream, chunk) {
  const data = chunk.subarray(0, Math.max(0, outputLimit - outputBytes));
  if (data.length) {
    outputBytes += data.length;
    writeSync(log, data);
    stream.write(data);
  }
  if (!truncated && data.length !== chunk.length) {
    truncated = true;
    note('test output exceeded 2 MiB; remaining output omitted');
  }
}

async function processes() {
  if (isWindows) {
    const expression = 'Get-CimInstance Win32_Process | ForEach-Object { ' +
      '"$($_.ProcessId) $($_.ParentProcessId) $([Math]::Max([long]$_.WorkingSetSize,[long]$_.PrivatePageCount)) $($_.CreationDate.ToFileTimeUtc())" }';
    const { stdout } = await exec('powershell.exe', ['-NoProfile', '-NonInteractive', '-Command', expression],
      { timeout: 5000, windowsHide: true });
    return stdout.split('\n').flatMap(line => {
      const p = line.trim().match(/^(\d+) (\d+) (\d+) (\d+)$/);
      return p ? [{ pid: +p[1], ppid: +p[2], bytes: +p[3], start: p[4] }] : [];
    });
  }

  const { stdout } = await exec('/bin/ps', ['-axo', 'pid=,ppid=,pgid=,rss=,lstart='], { timeout: 1000 });
  return stdout.split('\n').flatMap(line => {
    const p = line.trim().match(/^(\d+)\s+(\d+)\s+(\d+)\s+(\d+)\s+(.+)$/);
    return p ? [{ pid: +p[1], ppid: +p[2], group: +p[3], bytes: +p[4] * 1024, start: p[5] }] : [];
  });
}

const known = new Map();
function ownedProcesses(rows, pid, rootRunning) {
  if (!pid) return [];
  const owned = new Map(rows.filter(p =>
    (rootRunning && p.pid === pid) || p.group === pid || known.get(p.pid) === p.start
  ).map(p => [p.pid, p]));
  while (true) {
    const children = rows.filter(p => owned.has(p.ppid) && !owned.has(p.pid));
    if (!children.length) break;
    for (const p of children) owned.set(p.pid, p);
  }
  for (const p of owned.values()) known.set(p.pid, p.start);
  return [...owned.values()];
}

async function memoryUsage(rows) {
  if (process.platform !== 'darwin' || !rows.length) return rows;
  try {
    const { stdout } = await exec('/usr/bin/footprint',
      ['--noCategories', '--format', 'bytes', ...rows.map(p => String(p.pid))],
      { timeout: 950 });
    const footprint = new Map([...stdout.matchAll(/\[(\d+)\]:[^\n]*Footprint:\s+(\d+) B/g)]
      .map(match => [+match[1], +match[2]]));
    return rows.map(p => ({ ...p, bytes: Math.max(p.bytes, footprint.get(p.pid) ?? 0) }));
  } catch {
    return rows; // RSS still bounds live memory if footprint misses an exiting PID.
  }
}

async function stopOwned(pid, rootRunning, hard) {
  const signal = hard ? 'SIGKILL' : 'SIGTERM';
  if (!isWindows) {
    try {
      process.kill(-pid, signal);
    } catch (error) {
      if (error.code !== 'ESRCH') throw error;
    }
  }
  const rows = ownedProcesses(await processes(), pid, rootRunning);
  for (const p of rows) {
    if (p.group === pid) continue; // POSIX process group was signaled above.
    try {
      if (isWindows) {
        await exec('taskkill.exe', ['/PID', String(p.pid), '/T', '/F'], { timeout: 5000, windowsHide: true });
      } else {
        process.kill(p.pid, signal);
      }
    } catch (error) {
      if (error.code !== 'ESRCH' && !isWindows) throw error;
    }
  }
}

note(`log: ${logfile}`);
note(`start cwd=${process.cwd()} args=${JSON.stringify(nodeArgs)} memory=${memoryMiB} MiB timeout=${timeoutMs} ms`);
const nodeOptions = [process.env.NODE_OPTIONS, '--max-old-space-size=2048'].filter(Boolean).join(' ');
const child = spawn(process.execPath, nodeArgs, {
  detached: true, stdio: ['inherit', 'pipe', 'pipe'], windowsHide: true,
  env: { ...process.env, NODE_OPTIONS: nodeOptions },
});
child.stdout.on('data', data => relay(process.stdout, data));
child.stderr.on('data', data => relay(process.stderr, data));
let exit;
const closed = once(child, 'close').catch(() => []);
child.on('exit', (code, signal) => { exit = { code, signal }; });
child.on('error', error => { exit = { code: 1 }; note(`spawn failed: ${error.message}`); });
let interrupted;
const interruptCodes = { SIGINT: 130, SIGTERM: 143, ...(!isWindows && { SIGHUP: 129 }) };
for (const signal of Object.keys(interruptCodes)) {
  process.on(signal, () => { interrupted ??= signal; });
}
const deadline = performance.now() + timeoutMs;
let stop;
let peak = 0;
let samples = 0;

try {
  while (!exit && !stop) {
    if (interrupted) {
      stop = { reason: interrupted, code: interruptCodes[interrupted] };
    } else if (performance.now() >= deadline) {
      stop = { reason: 'timeout', code: 124 };
    } else {
      const rows = ownedProcesses(await processes(), child.pid, !exit);
      const usage = await memoryUsage(rows);
      const total = usage.reduce((sum, p) => sum + p.bytes, 0);
      samples++;
      peak = Math.max(peak, total);
      if (total > memoryMiB * MiB) {
        stop = { reason: 'memory limit', code: 137 };
        note(`over limit: ${Math.round(total / MiB)} MiB; ${usage.sort((a, b) => b.bytes - a.bytes)
          .slice(0, 10).map(p => `pid=${p.pid}:${Math.round(p.bytes / MiB)}MiB`).join(' ')}`);
      }
      if (!exit && !stop) await delay(Math.max(0, Math.min(pollMs, deadline - performance.now())));
    }
  }
} catch (error) {
  stop = { reason: `monitor error: ${error.message}`, code: 125 };
}

try {
  if (stop) note(`stopping test tree pid=${child.pid} reason=${stop.reason}`);
  if (child.pid) {
    if (stop && !isWindows) {
      try {
        await stopOwned(child.pid, !exit, false);
      } finally {
        await delay(300);
        await stopOwned(child.pid, !exit, true);
      }
    } else {
      await stopOwned(child.pid, !exit, true);
    }
    const remaining = ownedProcesses(await processes(), child.pid, !exit).filter(p => p.bytes > 0);
    if (remaining.length) {
      note(`cleanup pending pids: ${remaining.map(p => p.pid).join(',')}`);
      stop ??= { code: 125 };
    }
  }
} catch (error) {
  note(`cleanup error: ${error.message}`);
  stop ??= { code: 125 };
}
let closeTimer;
await Promise.race([closed, new Promise(resolve => {
  closeTimer = setTimeout(() => {
    child.stdout.destroy();
    child.stderr.destroy();
    child.unref();
    resolve();
  }, 1500);
})]);
clearTimeout(closeTimer);
process.exitCode = stop?.code ?? exit?.code ?? (exit?.signal === 'SIGABRT' ? 134 : 1);
note(`finished exit=${process.exitCode} peak=${Math.ceil(peak / MiB)} MiB samples=${samples}${exit?.signal ? ` child-signal=${exit.signal}` : ''}`);
closeSync(log);
