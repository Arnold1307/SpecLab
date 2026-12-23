import http from 'k6/http';
import { check, sleep, group } from 'k6';

export const options = {
  stages: [
    { duration: '30s', target: 10 },  // ramp-up to 10 users
    { duration: '1m', target: 25 },   // ramp-up to 25 users
    { duration: '2m', target: 25 },   // stay at 25 users
    { duration: '30s', target: 0 },   // ramp-down to 0 users
  ],
  thresholds: {
    http_req_duration: ['p(95)<500', 'p(99)<1000'], // 95% under 500ms, 99% under 1s
    http_req_failed: ['rate<0.1'], // failure rate under 10%
  },
};

const BASE_URL = 'http://localhost:8080';
// Account for the load test (set LOAD_USERNAME / LOAD_PASSWORD). Sessions are cookie based;
// state-changing requests also need the CSRF header.
// The session and CSRF cookies are read from the login response and sent as explicit headers:
// the k6 cookie jar dropped the session after the first request in our runs (401 from then on).
const USERNAME = __ENV.LOAD_USERNAME || '';
const PASSWORD = __ENV.LOAD_PASSWORD || '';

let loggedIn = false;
let sessionCookie = '';
let xsrfToken = '';

function login() {
  http.get(`${BASE_URL}/api/auth/status`, { tags: { name: 'auth_status' } });
  const cookies = http.cookieJar().cookiesForURL(BASE_URL);
  const res = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ username: USERNAME, password: PASSWORD }),
    {
      headers: {
        'Content-Type': 'application/json',
        'X-XSRF-TOKEN': cookies['XSRF-TOKEN'] ? cookies['XSRF-TOKEN'][0] : '',
      },
      tags: { name: 'login' },
    },
  );
  check(res, { 'login ok': (r) => r.status === 200 });
  if (res.status === 200) {
    // The login response sets a fresh XSRF-TOKEN after an expired one; the last one is valid.
    const xsrf = res.cookies['XSRF-TOKEN'];
    const session = res.cookies['SESSION'];
    xsrfToken = xsrf ? xsrf[xsrf.length - 1].value : '';
    sessionCookie = session ? `SESSION=${session[0].value}` : '';
  }
  return res.status === 200 && sessionCookie !== '';
}

export default function () {
  if (!loggedIn) {
    loggedIn = login();
    if (!loggedIn) {
      sleep(1);
      return;
    }
  }
  const headers = { Cookie: `${sessionCookie}; XSRF-TOKEN=${xsrfToken}`, 'X-XSRF-TOKEN': xsrfToken };
  // Scenario 1: Basic API health check
  group('Health Check', () => {
    const res = http.get(`${BASE_URL}/api/board`, {
      headers,
      tags: { name: 'board_list' },
    });
    check(res, { 'status is 200': (r) => r.status === 200 });
  });

  sleep(0.5);

  // Scenario 2: Create work item and start workshop
  group('Workshop Flow', () => {
    // Get available tickets
    const ticketsRes = http.get(`${BASE_URL}/api/tickets/open`, {
      headers,
      tags: { name: 'tickets_list' },
    });
    check(ticketsRes, { 'tickets loaded': (r) => r.status === 200 });

    const tickets = JSON.parse(ticketsRes.body);
    if (tickets.length > 0) {
      const ticketKey = tickets[0].key;

      // Create work item from ticket
      const createRes = http.post(
        `${BASE_URL}/api/work-items/from-ticket`,
        JSON.stringify({ ticketKey }),
        {
          headers: { ...headers, 'Content-Type': 'application/json' },
          tags: { name: 'create_work_item' },
        },
      );
      check(createRes, { 'work item created': (r) => r.status === 200 || r.status === 201 });

      if (createRes.status === 200 || createRes.status === 201) {
        const item = JSON.parse(createRes.body);
        const itemKey = item.key;

        // Start workshop
        const workshopRes = http.post(
          `${BASE_URL}/api/work-items/${itemKey}/workshop`,
          null,
          {
            headers,
            tags: { name: 'start_workshop' },
          },
        );
        check(workshopRes, { 'workshop started': (r) => r.status === 200 });

        if (workshopRes.status === 200) {
          const session = JSON.parse(workshopRes.body);
          const sessionId = session.id;

          // Get initial question
          const questionRes = http.post(`${BASE_URL}/api/workshops/${sessionId}/next`, null, {
            headers,
            tags: { name: 'get_question' },
            timeout: '40s', // AI calls can take time
          });
          check(questionRes, { 'question retrieved': (r) => r.status === 200 });

          sleep(1);

          // Submit answer (if question exists)
          if (questionRes.status === 200) {
            const session = JSON.parse(questionRes.body);
            if (session.pendingQuestionId) {
              const answerRes = http.post(
                `${BASE_URL}/api/workshops/${sessionId}/answers`,
                JSON.stringify({
                  questionId: session.pendingQuestionId,
                  text: 'Test answer for load testing',
                }),
                {
                  headers: { ...headers, 'Content-Type': 'application/json' },
                  tags: { name: 'submit_answer' },
                },
              );
              check(answerRes, { 'answer submitted': (r) => r.status === 200 });
            }
          }
        }
      }
    }
  });

  sleep(0.5);

  // Scenario 3: Approval workflow
  group('Approval Workflow', () => {
    // Get board (list of items)
    const boardRes = http.get(`${BASE_URL}/api/board?query=REVIEW`, {
      headers,
      tags: { name: 'board_filter' },
    });
    check(boardRes, { 'board filtered': (r) => r.status === 200 });

    const board = JSON.parse(boardRes.body);
    if (board.columns && board.columns.length > 0) {
      const column = board.columns[0];
      if (column.cards && column.cards.length > 0) {
        const card = column.cards[0];

        // Move card to next stage
        const moveRes = http.patch(
          `${BASE_URL}/api/work-items/${card.key}/stage`,
          JSON.stringify({ stage: 'APPROVAL' }),
          {
            headers: { ...headers, 'Content-Type': 'application/json' },
            tags: { name: 'move_stage' },
          },
        );
        check(moveRes, { 'stage moved': (r) => r.status === 200 });
      }
    }
  });

  sleep(0.5);

  // Scenario 4: Timeline/overview operations
  group('Read Operations', () => {
    const timelineRes = http.get(`${BASE_URL}/api/my-day`, {
      headers,
      tags: { name: 'my_day' },
    });
    check(timelineRes, { 'my day loaded': (r) => r.status === 200 });

    const overviewRes = http.get(`${BASE_URL}/api/board`, {
      headers,
      tags: { name: 'board' },
    });
    check(overviewRes, { 'board loaded': (r) => r.status === 200 });
  });

  sleep(1);
}
