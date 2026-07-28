import http from 'k6/http'
import ws from 'k6/ws'
import { check, fail } from 'k6'
import { Counter, Trend } from 'k6/metrics'

const sendFailures = new Counter('chat_send_failures')
const realtimeLatency = new Trend('chat_realtime_latency', true)

export const options = {
  vus: Number(__ENV.VUS || 5),
  duration: __ENV.DURATION || '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<750'],
    chat_send_failures: ['count==0'],
    chat_realtime_latency: ['p(95)<1000'],
  },
}

const apiBaseUrl = __ENV.API_BASE_URL
const socketUrl = __ENV.WS_URL
const accessToken = __ENV.ACCESS_TOKEN
const conversationId = Number(__ENV.CONVERSATION_ID)
const origin = __ENV.ORIGIN

if (!apiBaseUrl || !socketUrl || !accessToken || !conversationId || !origin) {
  fail(
    'Set API_BASE_URL, WS_URL, ACCESS_TOKEN, CONVERSATION_ID and ORIGIN before running k6',
  )
}

export default function () {
  const clientMessageId = uuidV4()
  let sentAt = 0
  let received = false

  const response = ws.connect(socketUrl, {
    headers: { Origin: origin },
  }, (socket) => {
    socket.on('open', () => {
      socket.send(stompFrame('CONNECT', {
        'accept-version': '1.2',
        Authorization: `Bearer ${accessToken}`,
        'heart-beat': '10000,10000',
      }))
    })

    socket.on('message', (raw) => {
      if (raw.startsWith('CONNECTED')) {
        socket.send(stompFrame('SUBSCRIBE', {
          id: `events-${__VU}`,
          destination: '/user/queue/chat-events',
          ack: 'auto',
        }))
        sentAt = Date.now()
        const sendResponse = http.post(
          `${apiBaseUrl}/api/chat/conversations/${conversationId}/messages`,
          JSON.stringify({
            clientMessageId,
            content: `k6 vu=${__VU} iter=${__ITER}`,
            attachmentFileIds: [],
          }),
          {
            headers: {
              Authorization: `Bearer ${accessToken}`,
              'Content-Type': 'application/json',
            },
          },
        )
        const accepted = check(sendResponse, {
          'message persisted or idempotent': (result) => result.status === 201,
        })
        if (!accepted) {
          sendFailures.add(1)
          socket.close()
        }
        return
      }

      if (!raw.startsWith('MESSAGE')) return
      const body = raw.slice(raw.indexOf('\n\n') + 2).replace(/\u0000$/, '')
      const event = JSON.parse(body)
      if (
        event.type === 'MESSAGE_CREATED'
        && event.payload?.clientMessageId === clientMessageId
      ) {
        received = true
        realtimeLatency.add(Date.now() - sentAt)
        socket.send(stompFrame('DISCONNECT', { receipt: `bye-${__VU}` }))
        socket.close()
      }
    })

    socket.setTimeout(() => {
      if (!received) sendFailures.add(1)
      socket.close()
    }, 5000)
  })

  check(response, {
    'websocket upgraded': (result) => result && result.status === 101,
    'own realtime event received': () => received,
  })
}

function stompFrame(command, headers) {
  const headerLines = Object.entries(headers)
    .map(([name, value]) => `${name}:${value}`)
    .join('\n')
  return `${command}\n${headerLines}\n\n\u0000`
}

function uuidV4() {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (value) => {
    const random = Math.floor(Math.random() * 16)
    const nibble = value === 'x' ? random : ((random & 0x3) | 0x8)
    return nibble.toString(16)
  })
}
