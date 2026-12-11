const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');
const { spawn } = require('child_process');
const crypto = require('crypto');

const PORT = parseInt(process.env.PORT || '2358', 10);
const TIMEOUT_MS = parseInt(process.env.SANDBOX_TIMEOUT_MS || '5000', 10);
const MAX_OUTPUT_BYTES = 64 * 1024;

function runProcess(cmd, args, cwd, stdinText, timeoutMs) {
  return new Promise((resolve) => {
    const startNs = process.hrtime.bigint();
    const child = spawn(cmd, args, { cwd, stdio: ['pipe', 'pipe', 'pipe'] });

    let stdout = '';
    let stderr = '';
    let timedOut = false;

    const timer = setTimeout(() => {
      timedOut = true;
      child.kill('SIGKILL');
    }, timeoutMs);

    child.stdout.on('data', (chunk) => {
      if (stdout.length < MAX_OUTPUT_BYTES) stdout += chunk.toString('utf8');
    });
    child.stderr.on('data', (chunk) => {
      if (stderr.length < MAX_OUTPUT_BYTES) stderr += chunk.toString('utf8');
    });

    if (stdinText) {
      child.stdin.write(stdinText);
    }
    child.stdin.end();

    child.on('error', (err) => {
      clearTimeout(timer);
      const elapsedSec = Number(process.hrtime.bigint() - startNs) / 1e9;
      resolve({ code: 1, stdout, stderr: err.message, timedOut, elapsedSec });
    });

    child.on('close', (code) => {
      clearTimeout(timer);
      const elapsedSec = Number(process.hrtime.bigint() - startNs) / 1e9;
      resolve({ code: code ?? 1, stdout, stderr, timedOut, elapsedSec });
    });
  });
}

async function executeSubmission({ language_id, source_code, stdin }) {
  const langId = Number(language_id);
  const code = String(source_code || '');
  const input = String(stdin || '');

  if (!code.trim() || ![54, 62, 63, 71].includes(langId)) {
    return {
      statusCode: 422,
      body: {
        source_code: !code.trim() ? ["can't be blank"] : undefined,
        language_id: ![54, 62, 63, 71].includes(langId) ? ['unsupported language_id'] : undefined,
      },
    };
  }

  const workDir = fs.mkdtempSync(path.join(os.tmpdir(), `run-${crypto.randomBytes(6).toString('hex')}-`));
  try {
    let runRes;
    if (langId === 62) {
      // Java (OpenJDK)
      fs.writeFileSync(path.join(workDir, 'Main.java'), code, 'utf8');
      const compile = await runProcess('javac', ['Main.java'], workDir, '', 10000);
      if (compile.code !== 0) {
        return {
          statusCode: 201,
          body: {
            stdout: '',
            stderr: '',
            compile_output: compile.stderr || compile.stdout || 'Compilation failed',
            time: null,
            memory: null,
            status: { id: 6, description: 'Compilation Error' },
          },
        };
      }
      runRes = await runProcess('java', ['-Xmx256m', 'Main'], workDir, input, TIMEOUT_MS);
    } else if (langId === 71) {
      // Python 3
      fs.writeFileSync(path.join(workDir, 'script.py'), code, 'utf8');
      runRes = await runProcess('python3', ['script.py'], workDir, input, TIMEOUT_MS);
    } else if (langId === 54) {
      // C++ (GCC)
      fs.writeFileSync(path.join(workDir, 'main.cpp'), code, 'utf8');
      const compile = await runProcess('g++', ['-O2', 'main.cpp', '-o', 'main'], workDir, '', 10000);
      if (compile.code !== 0) {
        return {
          statusCode: 201,
          body: {
            stdout: '',
            stderr: '',
            compile_output: compile.stderr || compile.stdout || 'Compilation failed',
            time: null,
            memory: null,
            status: { id: 6, description: 'Compilation Error' },
          },
        };
      }
      runRes = await runProcess('./main', [], workDir, input, TIMEOUT_MS);
    } else {
      // JavaScript (Node.js)
      fs.writeFileSync(path.join(workDir, 'script.js'), code, 'utf8');
      runRes = await runProcess('node', ['script.js'], workDir, input, TIMEOUT_MS);
    }

    let status = { id: 3, description: 'Accepted' };
    if (runRes.timedOut) {
      status = { id: 5, description: 'Time Limit Exceeded' };
    } else if (runRes.code !== 0) {
      status = { id: 11, description: 'Runtime Error (NZEC)' };
    }

    return {
      statusCode: 201,
      body: {
        stdout: runRes.stdout,
        stderr: runRes.timedOut ? `Execution timed out after ${TIMEOUT_MS}ms` : runRes.stderr,
        compile_output: '',
        time: runRes.elapsedSec.toFixed(3),
        memory: Math.round(process.memoryUsage().rss / 1024),
        status,
      },
    };
  } finally {
    fs.rmSync(workDir, { recursive: true, force: true });
  }
}

const server = http.createServer((req, res) => {
  const urlPath = (req.url || '').split('?')[0];

  if (req.method === 'GET' && (urlPath === '/health' || urlPath === '/about')) {
    res.writeHead(200, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify({ status: 'UP', engine: 'gurukul-sandbox' }));
    return;
  }

  if (req.method === 'POST' && urlPath === '/submissions') {
    let raw = '';
    req.on('data', (chunk) => {
      raw += chunk;
      if (raw.length > 512 * 1024) {
        req.destroy();
      }
    });
    req.on('end', async () => {
      try {
        const payload = JSON.parse(raw || '{}');
        const result = await executeSubmission(payload);
        res.writeHead(result.statusCode, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify(result.body));
      } catch (err) {
        res.writeHead(400, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ error: err.message }));
      }
    });
    return;
  }

  res.writeHead(404, { 'Content-Type': 'application/json' });
  res.end(JSON.stringify({ error: 'Not Found' }));
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`gurukul-sandbox listening on :${PORT}`);
});
