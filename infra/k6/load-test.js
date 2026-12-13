import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';

const GATEWAY_URL = __ENV.GATEWAY_URL || 'http://localhost:8080';
const KEYCLOAK_URL = __ENV.KEYCLOAK_URL || 'http://localhost:8081';
const USERNAME = __ENV.PERF_USER || 'sateesh';
const PASSWORD = __ENV.PERF_PASS || 'admin123';
const TOTAL_REQUESTS = parseInt(__ENV.TOTAL_REQUESTS || '5000', 10);
const VUS = parseInt(__ENV.VUS || '50', 10);

const API_ITERS = Math.max(100, Math.floor(TOTAL_REQUESTS * 0.8));
const NOISY_ITERS = Math.max(250, Math.floor(TOTAL_REQUESTS * 0.1));
const BOT_ITERS = Math.max(50, TOTAL_REQUESTS - API_ITERS - NOISY_ITERS);

const apiOk = new Counter('api_200_ok');
const api429 = new Counter('api_429_rate_limited');
const api5xx = new Counter('api_5xx_errors');
const noisy429 = new Counter('noisy_tenant_429');
const botBlocked429 = new Counter('bot_blocked_429');

export const options = {
  scenarios: {
    multi_tenant_api: {
      executor: 'shared-iterations',
      vus: VUS,
      iterations: API_ITERS,
      maxDuration: '5m',
      exec: 'multiTenantApi',
    },
    noisy_tenant_rate_limit: {
      executor: 'shared-iterations',
      vus: 20,
      iterations: NOISY_ITERS,
      maxDuration: '2m',
      exec: 'noisyTenantFlood',
    },
    bot_login_flood: {
      executor: 'shared-iterations',
      vus: 10,
      iterations: BOT_ITERS,
      maxDuration: '2m',
      exec: 'botLoginFlood',
    },
  },
  thresholds: {
    api_5xx_errors: ['count==0'],
    api_200_ok: ['count>0'],
    bot_blocked_429: ['count>0'],
    http_req_duration: ['p(95)<500'],
  },
};

const API_PATHS = [
  '/api/v1/companies',
  '/api/v1/courses',
  '/api/v1/products',
  '/api/v1/quizzes',
  '/api/v1/notes',
  '/api/v1/resources',
];

export function setup() {
  const res = http.post(
    `${KEYCLOAK_URL}/realms/gurukul/protocol/openid-connect/token`,
    {
      client_id: 'gurukul-ui',
      grant_type: 'password',
      username: USERNAME,
      password: PASSWORD,
    },
    { headers: { 'Content-Type': 'application/x-www-form-urlencoded' } }
  );

  if (res.status !== 200) {
    throw new Error(`Failed to obtain Keycloak JWT: status=${res.status} body=${res.body}`);
  }
  const body = JSON.parse(res.body);
  return { token: body.access_token };
}

export function multiTenantApi(data) {
  const idx = __ITER % API_PATHS.length;
  const path = API_PATHS[idx];
  const tenantId = path === '/api/v1/companies' ? '1' : String((__ITER % 5) + 1);
  const res = http.get(`${GATEWAY_URL}${path}`, {
    headers: {
      Authorization: `Bearer ${data.token}`,
      'X-Company-Context': tenantId,
      'User-Agent': 'k6-load-test/1.0',
    },
  });

  if (res.status === 200) {
    apiOk.add(1);
  } else if (res.status === 429) {
    api429.add(1);
  } else if (res.status >= 500 || res.status === 0) {
    api5xx.add(1);
  }

  check(res, {
    'multi-tenant API no 5xx': (r) => r.status === 200 || r.status === 429,
  });
}

export function noisyTenantFlood(data) {
  const res = http.get(`${GATEWAY_URL}/api/v1/courses`, {
    headers: {
      Authorization: `Bearer ${data.token}`,
      'X-Company-Context': '999',
      'User-Agent': 'k6-noisy-tenant/1.0',
    },
  });

  if (res.status === 429) {
    noisy429.add(1);
  } else if (res.status >= 500 || res.status === 0) {
    api5xx.add(1);
  }

  check(res, {
    'noisy tenant gets 200 or 429': (r) => r.status === 200 || r.status === 429,
  });
}

export function botLoginFlood() {
  const res = http.post(
    `${GATEWAY_URL}/realms/gurukul/protocol/openid-connect/token`,
    {
      client_id: 'gurukul-ui',
      grant_type: 'password',
      username: 'bot_attacker',
      password: 'wrong_password',
    },
    {
      headers: {
        Host: 'localhost:8081',
        'Content-Type': 'application/x-www-form-urlencoded',
        'X-Forwarded-For': '198.51.100.250',
        'User-Agent': 'k6-bot-flood/1.0',
      },
    }
  );

  if (res.status === 429) {
    botBlocked429.add(1);
  } else if (res.status >= 500 || res.status === 0) {
    api5xx.add(1);
  }

  check(res, {
    'bot flood blocked or rejected cleanly': (r) => r.status === 429 || r.status === 400 || r.status === 401,
  });
}
