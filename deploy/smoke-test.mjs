// Checks a running TutorHub from the outside, then does the main flow in the sample center:
//   APP_DEMO_PASSWORD=... node deploy/smoke-test.mjs https://tutorhub.example.com
// Leaves one closed class and one student behind. Node 20 or later, nothing to install.
import assert from 'node:assert/strict'

const site = new URL(process.argv[2] ?? 'http://localhost:8080').origin
// Without HTTPS it is a development server, which has Swagger UI and plain cookies
const secure = site.startsWith('https:')
const password = process.env.APP_DEMO_PASSWORD
assert(password, 'Set APP_DEMO_PASSWORD')

const DAY = 24 * 60 * 60 * 1000
/** Vietnam date, some days from today. */
const day = (offset) => new Date(Date.now() + 7 * 60 * 60 * 1000 + offset * DAY).toISOString().slice(0, 10)
const random = (n) => Math.floor(Math.random() * n)
const time = (minutes) => `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`

let token
async function api(method, path, body, expected = [200, 201]) {
  const response = await fetch(`${site}/api${path}`, {
    method,
    headers: { ...(token && { Authorization: `Bearer ${token}` }), ...(body && { 'Content-Type': 'application/json' }) },
    body: body && JSON.stringify(body),
  })
  const text = await response.text()
  assert([expected].flat().includes(response.status), `${method} ${path}: ${response.status} ${text}`)
  return { response, data: text ? JSON.parse(text) : null, status: response.status }
}

async function step(name, action) {
  const start = Date.now()
  await action()
  console.log(`ok  ${name} (${Date.now() - start} ms)`)
}

await step('the server is ready', async () => {
  const deadline = Date.now() + 10 * 60 * 1000
  for (;;) {
    // Not ready before the sample center exists
    const health = await fetch(`${site}/actuator/health/readiness`).catch((error) => error)
    if (health.ok) return
    if (Date.now() > deadline) throw new Error(`not ready: ${health.status ?? health.cause ?? health}`)
    await new Promise((resolve) => setTimeout(resolve, 2000))
  }
})

if (secure) {
  await step('http:// moves to https://', async () => {
    const response = await fetch(site.replace('https:', 'http:'), { redirect: 'manual' })
    assert([301, 302, 307, 308].includes(response.status), `status ${response.status}`)
    assert(response.headers.get('location').startsWith(site), response.headers.get('location'))
  })
}

await step('the website opens, also on a deep link', async () => {
  const page = await fetch(`${site}/classes/1/attendance`)
  const html = await page.text()
  assert.equal(page.status, 200)
  const files = [...html.matchAll(/(?:src|href)="(\/assets\/[^"]+)"/g)].map((match) => match[1])
  assert(files.length > 0, 'the page has no scripts')
  for (const file of files) assert.equal((await fetch(site + file)).status, 200, file)
  assert.match(page.headers.get('content-security-policy') ?? '', /default-src 'self'/)
  if (secure) assert(page.headers.get('strict-transport-security'), 'no HSTS')
})

await step('developer tools and private data are closed', async () => {
  const docs = await (await fetch(`${site}/v3/api-docs`)).text()
  assert(!secure || !docs.includes('"openapi"'), '/v3/api-docs is open')
  await api('GET', '/classes', null, 401)
  await api('POST', '/auth/login', { email: 'chu@example.com', password: `${password}?` }, 401)
})

await step('the sample owner logs in', async () => {
  const { response, data } = await api('POST', '/auth/login', { email: 'chu@example.com', password })
  token = data.accessToken
  assert.match(response.headers.get('set-cookie'), /HttpOnly/)
  if (secure) assert.match(response.headers.get('set-cookie'), /Secure/)
})

let studyClass, student, lessons
const stamp = new Date().toISOString().slice(5, 19)
// Two lessons in the past, so attendance can be taken
const daysAgo = 8 + random(14)
const [firstDay, lastDay] = [day(-daysAgo), day(7 - daysAgo)]

await step('creates a class', async () => {
  const details = { name: `Kiểm tra ${stamp}`, subject: 'Toán', capacity: 5 }
  studyClass = (await api('POST', '/classes', { details })).data
})

await step('enrolls a student', async () => {
  student = (await api('POST', '/students', { fullName: `Học Sinh Kiểm Tra ${stamp}` })).data
  await api('POST', `/classes/${studyClass.id}/enrollments`, { studentId: student.id, startDate: firstDay })
})

await step('plans weekly lessons', async () => {
  const weekday = new Date(firstDay).toLocaleDateString('en', { weekday: 'long', timeZone: 'UTC' }).toUpperCase()
  for (let attempt = 1; ; attempt++) {
    // Around noon, when the sample center has no lessons; an earlier run may have left one
    const start = 11 * 60 + random(180)
    const { status, data } = await api('POST', `/classes/${studyClass.id}/schedules`,
      { daysOfWeek: [weekday], startTime: time(start), endTime: time(start + 5), from: firstDay, to: lastDay },
      attempt < 5 ? [201, 409] : 201)
    if (status === 201) break
    assert.equal(data.code, 'SCHEDULE_CONFLICT')
  }
  lessons = (await api('GET', `/sessions?from=${firstDay}&to=${lastDay}&classId=${studyClass.id}`)).data
  assert.deepEqual(lessons.map((lesson) => lesson.date), [firstDay, lastDay])
})

await step('takes attendance', async () => {
  for (const { id } of lessons) {
    const sheet = (await api('GET', `/sessions/${id}/attendance`)).data
    assert.deepEqual(sheet.students.map((row) => row.fullName), [student.fullName])
    await api('PUT', `/sessions/${id}/attendance`,
      { version: sheet.version, records: [{ enrollmentId: sheet.students[0].enrollmentId, status: 'PRESENT' }] })
  }
  const month = (await api('GET', `/classes/${studyClass.id}/attendance?month=${lastDay.slice(0, 7)}`)).data
  assert.equal(month.students[0].percent, 100)
})

await step('an unpaid invoice of the sample center has a VietQR code', async () => {
  const { items } = (await api('GET', '/invoices?size=1')).data
  const invoice = (await api('GET', `/invoices/${items[0].id}`)).data
  assert.equal(invoice.remaining, invoice.total - invoice.paid)
  assert.equal(invoice.transfer.amount, invoice.remaining)
  assert.match(invoice.transfer.qr, /^000201.*6304[0-9A-F]{4}$/)
})

await step('a payment notification with a wrong signature is refused', async () => {
  const { webhookPath } = (await api('GET', '/payment-integration')).data
  const response = await fetch(site + webhookPath, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-Signature': '0'.repeat(64) },
    body: JSON.stringify({ id: stamp, amount: 1000, content: 'HP', occurredAt: new Date().toISOString() }),
  })
  assert.equal(response.status, 401)
  assert.equal((await response.json()).code, 'INVALID_SIGNATURE')
  const matched = (await api('GET', '/payments/reconciliation?status=MATCHED&size=1')).data
  assert(matched.total > 0, 'no transfer of the sample center was matched')
  assert.equal(matched.items[0].unmatched, 0)
})

await step('only the class can open its files', async () => {
  const file = '%PDF-1.7 smoke test'
  const form = new FormData()
  form.append('file', new Blob([file]), 'kiem-tra.pdf')
  const upload = await fetch(`${site}/api/files`, { method: 'POST', headers: { Authorization: `Bearer ${token}` }, body: form })
  assert.equal(upload.status, 201, 'POST /files')
  const { id } = await upload.json()
  const material = { title: `Kiểm tra ${stamp}`, fileId: id }
  await api('POST', `/classes/${studyClass.id}/materials`, material)
  const open = (accessToken) => fetch(`${site}/api/files/${id}/download`, { headers: { Authorization: `Bearer ${accessToken}` } })
  assert.equal(await (await open(token)).text(), file)
  // The sample student is in another class
  const other = (await api('POST', '/auth/login', { email: 'hocsinh@example.com', password })).data
  const refused = await open(other.accessToken)
  assert.equal(refused.status, 404)
  await refused.text()
})

await step('the sample student sees homework and a published grade', async () => {
  const owner = token
  token = (await api('POST', '/auth/login', { email: 'hocsinh@example.com', password })).data.accessToken
  const { items: [self] } = (await api('GET', '/students')).data
  const homework = (await api('GET', `/students/${self.id}/assignments`)).data
  const graded = homework.find((row) => row.state === 'GRADED')
  assert(graded?.score > 0, 'no published grade')
  const { work } = (await api('GET', `/students/${self.id}/assignments/${graded.id}`)).data
  assert(work.feedback, 'no feedback')
  token = owner
})

await step('closes the class', async () => {
  await api('PATCH', `/classes/${studyClass.id}`, { status: 'CLOSED' })
})
