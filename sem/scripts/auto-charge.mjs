import {
  appendFileSync,
  mkdirSync,
  readFileSync,
  renameSync,
  unlinkSync,
  writeFileSync
} from 'node:fs';
import { dirname } from 'node:path';
import { spawn } from 'node:child_process';

const options = parseArguments(process.argv.slice(2));
const requiredOptions = [
  'order-id', 'charger-id', 'charger', 'id-tag', 'duration', 'power', 'interval', 'soc-start',
  'soc-end', 'battery', 'log', 'lock', 'lock-token', 'status'
];
for (const option of requiredOptions) {
  if (!options[option]) {
    throw new Error(`Missing required option: --${option}`);
  }
}
validateNumericOptions();

mkdirSync(dirname(options.log), { recursive: true });
const writeLog = (message) => {
  const line = `[${new Date().toISOString()}] ${message}`;
  appendFileSync(options.log, `${line}\n`, 'utf8');
  process.stdout.write(`${line}\n`);
};

function writeStatus(state, detail) {
  const status = {
    orderId: Number(options['order-id']),
    chargerId: options['charger-id'],
    workerPid: process.pid,
    state,
    detail,
    updatedAt: new Date().toISOString()
  };
  const temporaryFile = `${options.status}.${process.pid}.tmp`;
  writeFileSync(temporaryFile, `${JSON.stringify(status, null, 2)}\n`, 'utf8');
  renameSync(temporaryFile, options.status);
}

function claimLock() {
  const lock = JSON.parse(readFileSync(options.lock, 'utf8'));
  if (lock.token !== options['lock-token']) {
    throw new Error('Order lock ownership changed before worker startup');
  }
  lock.pid = process.pid;
  lock.state = 'running';
  lock.startedAt = new Date().toISOString();
  writeFileSync(options.lock, `${JSON.stringify(lock)}\n`, 'utf8');
}

try {
  claimLock();
  writeStatus('starting', '正在启动 SEM 工作进程');
} catch (error) {
  try {
    writeLog(`Worker initialization failed: ${error.message}`);
    writeStatus('failed', `Worker initialization failed: ${error.message}`);
  } finally {
    releaseLock();
  }
  process.exit(1);
}

const semCommand = options['sem-command'] || 'sem.cmd';
const sem = spawn(semCommand, ['run', '--charger', options.charger, '--env', 'local'], {
  cwd: options.workspace || process.cwd(),
  shell: process.platform === 'win32',
  stdio: ['pipe', 'pipe', 'pipe'],
  windowsHide: true
});

let bootSent = false;
let chargeSent = false;
let ending = false;
let requestedExitCode = null;
let forcedExitTimer;
const lineBuffers = { stdout: '', stderr: '' };
const connectionTimer = setTimeout(() => end(1, 'SEM connection timed out after 30 seconds'), 30000);
const completionTimer = setTimeout(
  () => end(1, 'SEM charge process exceeded its expected duration'),
  (Number(options.duration) + 120) * 1000
);

function send(command) {
  if (ending || sem.stdin.destroyed) {
    return;
  }
  writeLog(`-> ${command}`);
  sem.stdin.write(`${command}\n`);
}

function handleChunk(chunk, source) {
  const combined = lineBuffers[source] + chunk.toString();
  const lines = combined.split(/\r?\n/);
  lineBuffers[source] = lines.pop() ?? '';
  for (const line of lines) {
    handleLine(line, source);
  }
}

function flushLineBuffer(source) {
  if (lineBuffers[source]) {
    handleLine(lineBuffers[source], source);
    lineBuffers[source] = '';
  }
}

function handleLine(rawLine, source) {
  const line = rawLine.trim();
  if (!line) {
    return;
  }
  writeLog(`${source}: ${line}`);
  if (!bootSent && line === 'Connected') {
    bootSent = true;
    clearTimeout(connectionTimer);
    writeStatus('connected', 'WebSocket 已连接，正在进行 BootNotification');
    send('boot');
    return;
  }
  if (bootSent && !chargeSent && line.includes('BootNotification: status=Accepted')) {
    chargeSent = true;
    writeStatus('authorizing', '设备注册成功，正在授权并启动交易');
    send(`charge 1 ${options['id-tag']} ${options.duration} ${options.power} ${options.interval} ${options['soc-start']} ${options['soc-end']} ${options.battery}`);
    return;
  }
  if (line.includes('StartTransaction') && line.includes('Accepted')) {
    writeStatus('charging', '交易已接受，正在上报实时充电数据');
    return;
  }
  if (line.includes('Authorization failed') || line.includes('Session error:') || line.includes('StartTransaction error:')) {
    end(1, `SEM stopped charging: ${line}`);
    return;
  }
  if (line.includes('Session complete:')) {
    end(0, 'SEM charge session completed');
  }
}

function end(code, reason) {
  if (ending) {
    return;
  }
  ending = true;
  requestedExitCode = code;
  clearTimeout(connectionTimer);
  clearTimeout(completionTimer);
  writeLog(reason);
  writeStatus(code === 0 ? 'completed' : 'failed', reason);
  sem.stdin.end();
  // SEM 正常情况下会随 stdin 关闭退出；超时仍不退出时，只终止当前工作进程创建的子进程树。
  forcedExitTimer = setTimeout(forceStopSem, 10000);
}

function forceStopSem() {
  writeLog(`SEM did not exit gracefully; terminating child process tree pid=${sem.pid}`);
  if (!Number.isInteger(sem.pid)) {
    releaseLock();
    return;
  }
  if (process.platform === 'win32') {
    const killer = spawn('taskkill.exe', ['/PID', String(sem.pid), '/T', '/F'], {
      windowsHide: true,
      stdio: 'ignore'
    });
    killer.on('error', (error) => writeLog(`Failed to terminate SEM process tree: ${error.message}`));
  } else {
    sem.kill('SIGKILL');
  }
}

sem.stdout.on('data', (chunk) => handleChunk(chunk, 'stdout'));
sem.stderr.on('data', (chunk) => handleChunk(chunk, 'stderr'));
sem.on('error', (error) => end(1, `Failed to launch SEM: ${error.message}`));
sem.on('exit', (code, signal) => {
  clearTimeout(connectionTimer);
  clearTimeout(completionTimer);
  clearTimeout(forcedExitTimer);
  flushLineBuffer('stdout');
  flushLineBuffer('stderr');
  writeLog(`SEM exited: code=${code ?? 'none'} signal=${signal ?? 'none'}`);
  if (!ending) {
    const reason = `SEM exited before session completion: code=${code ?? 'none'} signal=${signal ?? 'none'}`;
    writeStatus('failed', reason);
    requestedExitCode = 1;
  }
  releaseLock();
  process.exitCode = requestedExitCode ?? (code === 0 ? 0 : 1);
});

for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, () => end(1, `Worker received ${signal}`));
}

function releaseLock() {
  try {
    const lock = JSON.parse(readFileSync(options.lock, 'utf8'));
    if (lock.token === options['lock-token']) {
      unlinkSync(options.lock);
    }
  } catch (error) {
    writeLog(`Lock cleanup skipped: ${error.message}`);
  }
}

function validateNumericOptions() {
  const positive = ['order-id', 'duration', 'power', 'interval', 'battery'];
  for (const key of positive) {
    if (!Number.isInteger(Number(options[key])) || Number(options[key]) <= 0) {
      throw new Error(`--${key} must be a positive integer`);
    }
  }
  const socStart = Number(options['soc-start']);
  const socEnd = Number(options['soc-end']);
  if (![socStart, socEnd].every((value) => Number.isInteger(value) && value >= 0 && value <= 100)) {
    throw new Error('--soc-start and --soc-end must be integers between 0 and 100');
  }
  if (socEnd < socStart) {
    throw new Error('--soc-end must be greater than or equal to --soc-start');
  }
  if (Number(options.interval) > Number(options.duration)) {
    throw new Error('--interval must not exceed --duration');
  }
  if (Number(options.power) > 500000 || Number(options.interval) > 3600
      || Number(options.battery) > 2000000 || Number(options.duration) > 86400) {
    throw new Error('numeric option exceeds the supported simulator limit');
  }
}

function parseArguments(args) {
  const result = {};
  for (let index = 0; index < args.length; index += 2) {
    const key = args[index];
    const value = args[index + 1];
    if (!key?.startsWith('--') || value === undefined) {
      throw new Error(`Invalid argument: ${key ?? ''}`);
    }
    result[key.slice(2)] = value;
  }
  return result;
}
