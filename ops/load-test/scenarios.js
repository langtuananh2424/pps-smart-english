import { sleep } from 'k6';
import exec from 'k6/execution';
import http from 'k6/http';
import { Counter, Rate, Trend } from 'k6/metrics';
import { burstWindowMs, canLaunch, chooseJourney, journeys, scoreArrived, studentClass } from './plan.mjs';

const smoke = __ENV.LT_SMOKE === '1';
const isBurst = __ENV.LT_SCENARIO === 'burst';
const fixture = JSON.parse(__ENV.LT_FIXTURE);
const baseUrl = __ENV.BASE_URL;
const weights = (__ENV.MIX_WEIGHTS || '').split(',').map(Number);
const burstSize = smoke ? 3 : 1500;
const warmupMs = smoke ? 20000 : 480000;
const gradingMs = smoke ? 24000 : 1800000;
const peakStartsMs = 360000;
const peakEndsMs = 660000;
const requestErrors = new Rate('request_errors');
const apiDuration = new Trend('learner_api_ms', true);
const submissions = new Counter('writing_submitted');
const scores = new Counter('writing_scored');
const scoreTime = new Trend('writing_to_score_ms', true);

if (fixture.classes.length !== (smoke ? 1 : 50) || fixture.classSize !== (smoke ? 3 : 30)) {
    throw new Error('Sai quy mô dữ liệu thử.');
}
if (!smoke && !isBurst && (weights.length !== journeys.length || weights.some(weight => !(weight > 0)))) {
    throw new Error('Thiếu tỷ lệ của kịch bản hỗn hợp.');
}

const mixedScenarios = smoke
    ? { executor: 'per-vu-iterations', vus: 3, iterations: 1, maxDuration: '40s', gracefulStop: '0s' }
    : {
        executor: 'ramping-vus', startVUs: 0,
        stages: [
            { duration: '2m', target: 100 },
            { duration: '2m', target: 500 },
            { duration: '2m', target: 1000 },
            { duration: '5m', target: 1000 },
            { duration: '1m', target: 0 },
        ],
        gracefulRampDown: '35s',
    };

const thresholds = { request_errors: ['rate<0.01'] };
if (isBurst) {
    thresholds.writing_submitted = [`count==${burstSize}`];
    thresholds.writing_scored = [`count==${burstSize}`];
    thresholds.writing_to_score_ms = [`max<=${gradingMs}`];
} else {
    for (const name of ['login', 'home', 'catalog', 'roadmap', 'open', 'draft', 'quiz_submit']) {
        thresholds[`http_reqs{name:${name}}`] = ['count>0'];
    }
    if (!smoke) {
        thresholds['learner_api_ms{phase:peak}'] = ['avg<=200', 'p(95)<=200'];
        thresholds['http_reqs{phase:peak}'] = ['count>0'];
        thresholds['request_errors{phase:peak}'] = ['rate<0.01'];
    }
}

export const options = {
    scenarios: isBurst ? {
        burst: {
            executor: 'per-vu-iterations', exec: 'burst', vus: burstSize, iterations: 1,
            maxDuration: smoke ? '50s' : '38m10s', gracefulStop: '0s',
        },
    } : { mixed: { ...mixedScenarios, exec: 'mixed' } },
    thresholds,
    maxRedirects: 0,
    systemTags: ['status', 'method', 'name', 'scenario', 'error_code', 'expected_response'],
    summaryTrendStats: ['avg', 'p(50)', 'p(95)', 'p(99)', 'max'],
};

const normalApi = new Set(['home', 'catalog', 'roadmap', 'quiz_submit']);
const quiz = { answers: [{ questionId: fixture.quizId, answer: { choiceId: fixture.choiceId } }] };
const essay = 'I agree that online learning is flexible. Students can review difficult topics, '
    + 'choose a study time, and practice from home. They also need a quiet place and a clear plan.';
let accessToken;
let tokenExpiresAt = 0;

function request(name, method, path, { body, expect = 200, read, headers = {}, pace = false } = {}) {
    const started = Date.now();
    const elapsed = pace && !smoke ? started - exec.scenario.startTime : 0;
    const phase = elapsed >= peakStartsMs && elapsed < peakEndsMs ? 'peak' : 'other';
    const tags = { name, phase };
    const response = http.request(method, baseUrl + path, body === undefined ? null : JSON.stringify(body), {
        headers: {
            ...(accessToken && { Authorization: `Bearer ${accessToken}` }),
            ...(body !== undefined && { 'Content-Type': 'application/json' }),
            ...headers,
        },
        tags,
        responseType: read ? 'text' : 'none',
        responseCallback: http.expectedStatuses(expect),
        timeout: '10s',
    });
    let result = null;
    if (response.status === expect) {
        try {
            result = read ? read(response.json()) : true;
        } catch {
            result = null;
        }
    }
    requestErrors.add(!result, tags);
    if (normalApi.has(name)) apiDuration.add(response.timings.duration, tags);
    if (pace && !smoke) sleep(Math.max(0, (10000 - (Date.now() - started)) / 1000));
    return result;
}

export function setup() {
    const course = request('test_database', 'GET', `/api/catalog/courses/${__ENV.LT_PREFIX}`, {
        read: data => data.slug === __ENV.LT_PREFIX && data.courseId === fixture.courseId,
    });
    if (!course) exec.test.abort('BASE_URL không trỏ vào database thử vừa tạo.');
    if (isBurst) {
        submissions.add(0);
        scores.add(0);
    }
}

function login(pace = false) {
    if (accessToken && Date.now() < tokenExpiresAt) return true;
    accessToken = undefined;
    const student = exec.vu.idInTest;
    // Mỗi học viên dùng một IP mô phỏng trên stack cô lập để giữ giới hạn đăng nhập theo IP.
    const headers = { 'X-Real-IP': `198.18.${Math.floor(student / 256)}.${student % 256}` };
    const session = request('login', 'POST', '/api/auth/login', {
        body: { identifier: `${__ENV.LT_PREFIX}-s${student}`, password: __ENV.LT_PASSWORD },
        headers, pace,
        read: data => typeof data.accessToken === 'string' && data.expiresIn > 30 ? data : null,
    });
    if (!session) return false;
    accessToken = session.accessToken;
    tokenExpiresAt = Date.now() + (session.expiresIn - 30) * 1000;
    return true;
}

function journey(name) {
    const pace = true;
    switch (name) {
        case 'home':
            request(name, 'GET', '/api/me/today', { pace });
            break;
        case 'catalog':
            request(name, 'GET', '/api/catalog/courses', { pace });
            break;
        case 'roadmap':
            request(name, 'GET', `/api/me/courses/${fixture.courseId}/roadmap`, { pace });
            break;
        case 'practice': {
            const attempt = request('open', 'POST', `/api/banks/${fixture.quizBankId}/attempts`, {
                body: { courseId: fixture.courseId }, expect: 201, read: data => data.id, pace,
            });
            if (!attempt) return;
            request('draft', 'PUT', `/api/attempts/${attempt}/draft`, { body: quiz, pace });
            request('quiz_submit', 'POST', `/api/attempts/${attempt}/submit`, {
                body: quiz, read: data => data.score === 1 && data.maxScore === 1, pace,
            });
            break;
        }
    }
}

export function mixed() {
    if (!login(!smoke)) return;
    if (smoke) {
        journeys.forEach(journey);
    } else {
        journey(chooseJourney(weights, Math.random()));
    }
}

function sleepUntil(time) {
    sleep(Math.max(0, (time - Date.now()) / 1000));
}

export function burst() {
    const student = exec.vu.idInTest;
    const releaseAt = exec.scenario.startTime + warmupMs;
    const deadline = releaseAt + gradingMs;
    if (!smoke) sleepUntil(exec.scenario.startTime + student * 200);
    if (!login()) return;
    const classroom = studentClass(fixture, student);
    const sessionId = request('writing_start', 'POST', '/api/writing/sessions', {
        body: { questionId: fixture.writingId, assignmentId: classroom.assignmentId },
        expect: 201, read: data => data.sessionId,
    });
    if (!sessionId) return;

    sleepUntil(releaseAt);
    const startedAt = Date.now();
    if (!canLaunch(startedAt, releaseAt)) return;
    const jobId = request('writing_submit', 'POST', `/api/writing/sessions/${sessionId}/submit`, {
        body: { finalText: essay }, expect: 202, read: data => data.jobId,
        headers: { 'Idempotency-Key': `${__ENV.LT_PREFIX}-writing-${student}` },
    });
    if (!jobId) return;
    submissions.add(1);

    const pollMs = smoke ? 1000 : 15000;
    sleepUntil(releaseAt + burstWindowMs + Math.floor((student - 1) * pollMs / burstSize));
    while (Date.now() < deadline && login()) {
        if (Date.now() >= deadline) return;
        const mine = request('writing_score', 'GET', `/api/classes/${classroom.id}/assignments/${classroom.assignmentId}/mine`, {
            read: data => data,
        });
        const now = Date.now();
        if (scoreArrived(mine, sessionId, now, deadline)) {
            scores.add(1);
            scoreTime.add(now - startedAt);
            return;
        }
        if (!mine) return;
        sleepUntil(Math.min(deadline, now + pollMs));
    }
}
