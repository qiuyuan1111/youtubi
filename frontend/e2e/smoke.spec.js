import { expect, test } from '@playwright/test'

let backendReady = false

test.beforeAll(async ({ request }) => {
  try {
    const response = await request.get('http://localhost:8080/api/categories', { timeout: 3000 })
    backendReady = response.ok()
  } catch {
    backendReady = false
  }
})

test('visitor can switch to the recommendation feed', async ({ page }) => {
  test.skip(!backendReady, '后端 (http://localhost:8080) 未启动，跳过 E2E 用例')
  await page.goto('/')
  await expect(page.getByRole('heading', { name: '最新发布' })).toBeVisible()
  await page.getByRole('button', { name: '为你推荐' }).click()
  await expect(page.getByRole('heading', { name: '为你推荐' })).toBeVisible()
  await expect(page).toHaveURL(/sort=recommend/)
})

test('visitor can register and log out', async ({ page }) => {
  test.skip(!backendReady, '后端 (http://localhost:8080) 未启动，跳过 E2E 用例')
  const username = 'e2e' + Date.now().toString(36)
  await page.goto('/login')
  await page.getByRole('button', { name: '没有账号？立即注册' }).click()
  await page.locator('#username').fill(username)
  await page.locator('#nickname').fill('E2E 用户')
  await page.locator('#password').fill('secret1')
  await page.getByRole('button', { name: '注册并登录' }).click()

  await expect(page.getByRole('button', { name: '退出登录' })).toBeVisible()
  await page.getByRole('button', { name: '退出登录' }).click()
  await expect(page.getByRole('link', { name: '登录', exact: true }).first()).toBeVisible()
})

test('recommendation cards show a reason', async ({ page, request }) => {
  test.skip(!backendReady, '后端 (http://localhost:8080) 未启动，跳过 E2E 用例')

  const login = await request.post('/api/auth/login', {
    data: { username: 'admin', password: 'admin123' }
  })
  test.skip(!login.ok(), 'seed 管理员不可用（如自定义了 8080 管理员密码），跳过推荐理由用例')
  const adminToken = (await login.json()).token

  const username = 'e2e' + Date.now().toString(36)
  const register = await request.post('/api/auth/register', {
    data: { username, password: 'secret1', nickname: 'E2E Up' }
  })
  const token = (await register.json()).token
  const categories = await (await request.get('/api/categories')).json()

  const mp4 = Buffer.alloc(24)
  mp4[3] = 24
  mp4.write('ftyp', 4, 'ascii')
  mp4.write('isom', 8, 'ascii')
  mp4.write('isom', 16, 'ascii')
  mp4.write('mp41', 20, 'ascii')
  const upload = await request.post('/api/videos', {
    headers: { Authorization: `Bearer ${token}` },
    multipart: {
      video: { name: 'clip.mp4', mimeType: 'video/mp4', buffer: mp4 },
      title: 'E2E 推荐理由视频',
      description: 'E2E 造数视频',
      categoryId: String(categories[0].id)
    }
  })
  expect(upload.ok()).toBeTruthy()
  const videoId = (await upload.json()).id
  const approve = await request.patch(`/api/admin/videos/${videoId}/status`, {
    headers: { Authorization: `Bearer ${adminToken}` },
    data: { status: 1 }
  })
  expect(approve.ok()).toBeTruthy()

  await page.goto('/')
  await page.getByRole('button', { name: '为你推荐' }).click()
  const cards = page.locator('.video-card')
  await expect(cards.first()).toBeVisible()
  await expect(cards.first().locator('.reason-chip')).toBeVisible()
})

test('admin can open the audit tab', async ({ page }) => {
  test.skip(!backendReady, '后端 (http://localhost:8080) 未启动，跳过 E2E 用例')
  const username = process.env.E2E_ADMIN_USERNAME
  const password = process.env.E2E_ADMIN_PASSWORD
  test.skip(!username || !password, '设置 E2E_ADMIN_USERNAME / E2E_ADMIN_PASSWORD 后运行管理端用例')

  await page.goto('/login')
  await page.locator('#username').fill(username)
  await page.locator('#password').fill(password)
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page.getByRole('button', { name: '退出登录' })).toBeVisible()

  await page.goto('/admin')
  await page.getByRole('button', { name: '审计日志' }).click()
  await expect(page.getByRole('heading', { name: '审计日志' })).toBeVisible()
})
