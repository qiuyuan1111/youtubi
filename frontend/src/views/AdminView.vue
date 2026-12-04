<script setup>
import { onMounted, ref } from 'vue'
import api, { errorMessage } from '../api'
import { auth } from '../auth'

const tab = ref('overview')
const loading = ref(true)
const error = ref('')
const stats = ref({})
const users = ref([])
const videos = ref([])
const comments = ref([])
const categories = ref([])
const tags = ref([])
const danmaku = ref([])
const auditLogs = ref([])
const newCategoryName = ref('')
const newTagName = ref('')

const usersPage = ref(0)
const usersTotalPages = ref(0)
const videosPage = ref(0)
const videosTotalPages = ref(0)
const commentsPage = ref(0)
const commentsTotalPages = ref(0)
const danmakuPage = ref(0)
const danmakuTotalPages = ref(0)
const auditPage = ref(0)
const auditTotalPages = ref(0)

const PAGE_SIZE = 10

async function loadCategories() {
  const { data } = await api.get('/admin/categories')
  categories.value = data
}

async function loadTags() {
  const { data } = await api.get('/admin/tags')
  tags.value = data
}

async function loadDanmaku(page = 0) {
  const { data } = await api.get('/admin/danmaku', { params: { page, size: PAGE_SIZE } })
  if (!data.content.length && page > 0) return loadDanmaku(page - 1)
  danmaku.value = data.content
  danmakuPage.value = data.page
  danmakuTotalPages.value = data.totalPages
}

async function loadAudit(page = 0) {
  const { data } = await api.get('/admin/audit-logs', { params: { page, size: PAGE_SIZE } })
  if (!data.content.length && page > 0) return loadAudit(page - 1)
  auditLogs.value = data.content
  auditPage.value = data.page
  auditTotalPages.value = data.totalPages
}

async function loadDashboard() {
  const { data } = await api.get('/admin/dashboard')
  stats.value = data
}

async function loadUsers(page = 0) {
  const { data } = await api.get('/admin/users', { params: { page, size: PAGE_SIZE } })
  if (!data.content.length && page > 0) return loadUsers(page - 1)
  users.value = data.content
  usersPage.value = data.page
  usersTotalPages.value = data.totalPages
}

async function loadVideos(page = 0) {
  const { data } = await api.get('/admin/videos', { params: { page, size: PAGE_SIZE } })
  if (!data.content.length && page > 0) return loadVideos(page - 1)
  videos.value = data.content
  videosPage.value = data.page
  videosTotalPages.value = data.totalPages
}

async function loadComments(page = 0) {
  const { data } = await api.get('/admin/comments', { params: { page, size: PAGE_SIZE } })
  if (!data.content.length && page > 0) return loadComments(page - 1)
  comments.value = data.content
  commentsPage.value = data.page
  commentsTotalPages.value = data.totalPages
}

async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    await Promise.all([
      loadDashboard(), loadUsers(0), loadVideos(0), loadComments(0),
      loadCategories(), loadTags(), loadDanmaku(0), loadAudit(0)
    ])
  } catch (exception) {
    error.value = errorMessage(exception)
  } finally {
    loading.value = false
  }
}

async function toggleUser(user) {
  error.value = ''
  try {
    const status = user.status === 1 ? 0 : 1
    await api.patch(`/admin/users/${user.id}/status`, { status })
    await Promise.all([loadUsers(usersPage.value), loadDashboard()])
  } catch (exception) {
    error.value = errorMessage(exception)
  }
}

async function setVideoStatus(video, status) {
  error.value = ''
  try {
    await api.patch(`/admin/videos/${video.id}/status`, { status })
    await Promise.all([loadVideos(videosPage.value), loadDashboard()])
  } catch (exception) {
    error.value = errorMessage(exception)
  }
}

async function removeVideo(video) {
  if (!confirm(`确定永久删除视频“${video.title}”吗？相关评论、点赞和收藏也会删除。`)) return
  error.value = ''
  try {
    await api.delete(`/admin/videos/${video.id}`)
    await Promise.all([loadVideos(videosPage.value), loadComments(commentsPage.value), loadDashboard()])
  } catch (exception) {
    error.value = errorMessage(exception)
  }
}

async function toggleComment(comment) {
  error.value = ''
  try {
    const status = comment.status === 1 ? 0 : 1
    await api.patch(`/admin/comments/${comment.id}/status`, { status })
    await Promise.all([loadComments(commentsPage.value), loadDashboard()])
  } catch (exception) {
    error.value = errorMessage(exception)
  }
}

function formatTime(value) {
  return value ? new Date(value).toLocaleString('zh-CN') : '—'
}

function videoStatus(status) {
  return status === 1 ? '已发布' : status === 2 ? '已下架' : '待审核'
}

function videoStatusClass(status) {
  return status === 1 ? 'ok' : status === 2 ? 'off' : 'pending'
}

async function createCategory() {
  if (!newCategoryName.value.trim()) return
  error.value = ''
  try {
    await api.post('/admin/categories', { name: newCategoryName.value.trim(), sortOrder: categories.value.length + 1 })
    newCategoryName.value = ''
    await loadCategories()
  } catch (exception) {
    error.value = errorMessage(exception)
  }
}

async function saveCategory(category) {
  error.value = ''
  try {
    await api.put(`/admin/categories/${category.id}`, {
      name: category.name,
      status: category.status,
      sortOrder: category.sortOrder
    })
    await Promise.all([loadCategories(), loadDashboard()])
  } catch (exception) {
    error.value = errorMessage(exception)
  }
}

async function createTag() {
  if (!newTagName.value.trim()) return
  error.value = ''
  try {
    await api.post('/admin/tags', { name: newTagName.value.trim() })
    newTagName.value = ''
    await loadTags()
  } catch (exception) {
    error.value = errorMessage(exception)
  }
}

async function saveTag(tag) {
  error.value = ''
  try {
    await api.put(`/admin/tags/${tag.id}`, { name: tag.name, status: tag.status })
    await loadTags()
  } catch (exception) {
    error.value = errorMessage(exception)
  }
}

async function toggleDanmaku(item) {
  error.value = ''
  try {
    await api.patch(`/admin/danmaku/${item.id}/status`, { status: item.status === 1 ? 0 : 1 })
    await loadDanmaku(danmakuPage.value)
  } catch (exception) {
    error.value = errorMessage(exception)
  }
}

async function retryMedia(video) {
  error.value = ''
  try {
    await api.post(`/admin/videos/${video.id}/media/retry`)
    await loadVideos(videosPage.value)
  } catch (exception) {
    error.value = errorMessage(exception)
  }
}

function mediaStatusText(status) {
  return status === 2 ? '已就绪' : status === 1 ? '处理中' : status === 3 ? '处理失败' : '待处理'
}

function actionText(action) {
  const map = {
    VIDEO_STATUS: '视频状态',
    VIDEO_DELETE: '删除视频',
    USER_DISABLE: '禁用用户',
    USER_ENABLE: '恢复用户',
    COMMENT_HIDE: '隐藏评论',
    COMMENT_RESTORE: '恢复评论',
    DANMAKU_HIDE: '隐藏弹幕',
    DANMAKU_RESTORE: '恢复弹幕',
    DANMAKU_DELETE: '删除弹幕',
    CATEGORY_CREATE: '新增分类',
    CATEGORY_UPDATE: '修改分类',
    TAG_CREATE: '新增标签',
    TAG_UPDATE: '修改标签',
    MEDIA_RETRY: '重试媒体处理'
  }
  return map[action] || action
}

onMounted(loadAll)
</script>

<template>
  <div class="admin-page">
    <header class="admin-header">
      <div>
        <p class="eyebrow">ADMIN CONSOLE</p>
        <h1>内容管理</h1>
        <p>你好，{{ auth.user?.nickname }}。在这里审核视频、管理用户和评论。</p>
      </div>
      <button class="secondary-button" type="button" @click="loadAll">刷新数据</button>
    </header>

    <nav class="admin-tabs" aria-label="管理功能">
      <button :class="{ active: tab === 'overview' }" @click="tab = 'overview'">概览</button>
      <button :class="{ active: tab === 'users' }" @click="tab = 'users'">用户</button>
      <button :class="{ active: tab === 'videos' }" @click="tab = 'videos'">视频</button>
      <button :class="{ active: tab === 'comments' }" @click="tab = 'comments'">评论</button>
      <button :class="{ active: tab === 'categories' }" @click="tab = 'categories'">分类</button>
      <button :class="{ active: tab === 'tags' }" @click="tab = 'tags'">标签</button>
      <button :class="{ active: tab === 'danmaku' }" @click="tab = 'danmaku'">弹幕</button>
      <button :class="{ active: tab === 'audit' }" @click="tab = 'audit'">审计日志</button>
    </nav>

    <p v-if="error" class="error admin-error">{{ error }}</p>
    <div v-if="loading" class="empty">正在加载管理数据……</div>

    <template v-else>
      <section v-if="tab === 'overview'" class="stats-grid">
        <article class="stat-card">
          <span>注册用户</span>
          <strong>{{ stats.totalUsers }}</strong>
          <small>{{ stats.activeUsers }} 个正常账号</small>
        </article>
        <article class="stat-card">
          <span>全部视频</span>
          <strong>{{ stats.totalVideos }}</strong>
          <small>{{ stats.publishedVideos }} 个正在展示</small>
        </article>
        <article class="stat-card">
          <span>待审核</span>
          <strong>{{ stats.pendingVideos }}</strong>
          <small>等待管理员处理</small>
        </article>
        <article class="stat-card">
          <span>下架视频</span>
          <strong>{{ stats.hiddenVideos }}</strong>
          <small>不会出现在首页</small>
        </article>
        <article class="stat-card">
          <span>全部评论</span>
          <strong>{{ stats.totalComments }}</strong>
          <small>{{ stats.visibleComments }} 条公开评论</small>
        </article>
      </section>

      <section v-else-if="tab === 'users'" class="admin-panel">
        <div class="panel-heading"><h2>用户管理</h2><span>第 {{ usersPage + 1 }} 页</span></div>
        <div class="table-wrap">
          <table>
            <thead><tr><th>用户</th><th>角色</th><th>注册时间</th><th>状态</th><th>操作</th></tr></thead>
            <tbody>
              <tr v-for="user in users" :key="user.id">
                <td><strong>{{ user.nickname }}</strong><small>@{{ user.username }}</small></td>
                <td><span class="role-badge" :class="{ admin: user.role === 'ADMIN' }">{{ user.role }}</span></td>
                <td>{{ formatTime(user.createTime) }}</td>
                <td><span class="status-badge" :class="user.status === 1 ? 'ok' : 'off'">{{ user.status === 1 ? '正常' : '已禁用' }}</span></td>
                <td><button class="table-action" :disabled="user.id === auth.user?.id" @click="toggleUser(user)">{{ user.status === 1 ? '禁用' : '恢复' }}</button></td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="usersTotalPages > 1" class="pager">
          <button class="table-action" :disabled="usersPage === 0" @click="loadUsers(usersPage - 1)">上一页</button>
          <span>第 {{ usersPage + 1 }} / {{ usersTotalPages }} 页</span>
          <button class="table-action" :disabled="usersPage + 1 >= usersTotalPages" @click="loadUsers(usersPage + 1)">下一页</button>
        </div>
      </section>

      <section v-else-if="tab === 'videos'" class="admin-panel">
        <div class="panel-heading"><h2>视频管理</h2><span>第 {{ videosPage + 1 }} 页</span></div>
        <div class="table-wrap">
          <table>
            <thead><tr><th>视频</th><th>作者</th><th>数据</th><th>状态</th><th>操作</th></tr></thead>
            <tbody>
              <tr v-for="video in videos" :key="video.id">
                <td><RouterLink class="item-link" :to="`/video/${video.id}`">{{ video.title }}</RouterLink><small>{{ video.categoryName }} · {{ formatTime(video.createTime) }}</small></td>
                <td>{{ video.authorName }}</td>
                <td>{{ video.viewCount }} 播放 · {{ video.commentCount }} 评论</td>
                <td>
                  <span class="status-badge" :class="videoStatusClass(video.status)">{{ videoStatus(video.status) }}</span>
                  <small>{{ mediaStatusText(video.mediaStatus) }}</small>
                </td>
                <td class="action-group">
                  <button v-if="video.status === 0" class="table-action" @click="setVideoStatus(video, 1)">通过</button>
                  <button v-else-if="video.status === 1" class="table-action" @click="setVideoStatus(video, 2)">下架</button>
                  <button v-else class="table-action" @click="setVideoStatus(video, 1)">恢复</button>
                  <button v-if="video.mediaStatus === 3" class="table-action" @click="retryMedia(video)">重试转码</button>
                  <button class="table-action danger" @click="removeVideo(video)">删除</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="videosTotalPages > 1" class="pager">
          <button class="table-action" :disabled="videosPage === 0" @click="loadVideos(videosPage - 1)">上一页</button>
          <span>第 {{ videosPage + 1 }} / {{ videosTotalPages }} 页</span>
          <button class="table-action" :disabled="videosPage + 1 >= videosTotalPages" @click="loadVideos(videosPage + 1)">下一页</button>
        </div>
      </section>

      <section v-else-if="tab === 'comments'" class="admin-panel">
        <div class="panel-heading"><h2>评论管理</h2><span>第 {{ commentsPage + 1 }} 页</span></div>
        <div class="table-wrap">
          <table>
            <thead><tr><th>评论内容</th><th>用户</th><th>视频</th><th>状态</th><th>操作</th></tr></thead>
            <tbody>
              <tr v-for="comment in comments" :key="comment.id">
                <td class="comment-cell">{{ comment.content }}<small>{{ formatTime(comment.createTime) }}</small></td>
                <td>{{ comment.nickname }}</td>
                <td><RouterLink class="item-link" :to="`/video/${comment.videoId}`">{{ comment.videoTitle }}</RouterLink></td>
                <td><span class="status-badge" :class="comment.status === 1 ? 'ok' : 'off'">{{ comment.status === 1 ? '公开' : '已隐藏' }}</span></td>
                <td><button class="table-action" @click="toggleComment(comment)">{{ comment.status === 1 ? '隐藏' : '恢复' }}</button></td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="commentsTotalPages > 1" class="pager">
          <button class="table-action" :disabled="commentsPage === 0" @click="loadComments(commentsPage - 1)">上一页</button>
          <span>第 {{ commentsPage + 1 }} / {{ commentsTotalPages }} 页</span>
          <button class="table-action" :disabled="commentsPage + 1 >= commentsTotalPages" @click="loadComments(commentsPage + 1)">下一页</button>
        </div>
      </section>

      <section v-else-if="tab === 'categories'" class="admin-panel">
        <div class="panel-heading">
          <h2>分类管理</h2>
          <div class="create-row">
            <input v-model="newCategoryName" maxlength="50" placeholder="新分类名称" @keyup.enter="createCategory" />
            <button class="table-action" @click="createCategory">新增</button>
          </div>
        </div>
        <div class="table-wrap">
          <table>
            <thead><tr><th>名称</th><th>排序</th><th>状态</th><th>操作</th></tr></thead>
            <tbody>
              <tr v-for="category in categories" :key="category.id">
                <td><input v-model="category.name" class="inline-input" maxlength="50" /></td>
                <td><input v-model.number="category.sortOrder" class="inline-input narrow" type="number" /></td>
                <td>
                  <select v-model.number="category.status" class="inline-input">
                    <option :value="1">启用</option>
                    <option :value="0">禁用</option>
                  </select>
                </td>
                <td><button class="table-action" @click="saveCategory(category)">保存</button></td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section v-else-if="tab === 'tags'" class="admin-panel">
        <div class="panel-heading">
          <h2>标签管理</h2>
          <div class="create-row">
            <input v-model="newTagName" maxlength="50" placeholder="新标签名称" @keyup.enter="createTag" />
            <button class="table-action" @click="createTag">新增</button>
          </div>
        </div>
        <div class="table-wrap">
          <table>
            <thead><tr><th>名称</th><th>使用次数</th><th>状态</th><th>操作</th></tr></thead>
            <tbody>
              <tr v-for="tag in tags" :key="tag.id">
                <td><input v-model="tag.name" class="inline-input" maxlength="50" /></td>
                <td>{{ tag.useCount }}</td>
                <td>
                  <select v-model.number="tag.status" class="inline-input">
                    <option :value="1">启用</option>
                    <option :value="0">禁用</option>
                  </select>
                </td>
                <td><button class="table-action" @click="saveTag(tag)">保存</button></td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section v-else-if="tab === 'danmaku'" class="admin-panel">
        <div class="panel-heading"><h2>弹幕管理</h2><span>第 {{ danmakuPage + 1 }} 页</span></div>
        <div class="table-wrap">
          <table>
            <thead><tr><th>弹幕</th><th>用户</th><th>视频</th><th>时间点</th><th>状态</th><th>操作</th></tr></thead>
            <tbody>
              <tr v-for="item in danmaku" :key="item.id">
                <td class="comment-cell"><span :style="{ color: item.color, fontWeight: 700 }">{{ item.content }}</span><small>{{ formatTime(item.createTime) }}</small></td>
                <td>{{ item.nickname }}</td>
                <td><RouterLink class="item-link" :to="`/video/${item.videoId}`">{{ item.videoTitle }}</RouterLink></td>
                <td>{{ Number(item.time).toFixed(1) }}s</td>
                <td><span class="status-badge" :class="item.status === 1 ? 'ok' : 'off'">{{ item.status === 1 ? '显示' : '已隐藏' }}</span></td>
                <td><button class="table-action" @click="toggleDanmaku(item)">{{ item.status === 1 ? '隐藏' : '恢复' }}</button></td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="danmakuTotalPages > 1" class="pager">
          <button class="table-action" :disabled="danmakuPage === 0" @click="loadDanmaku(danmakuPage - 1)">上一页</button>
          <span>第 {{ danmakuPage + 1 }} / {{ danmakuTotalPages }} 页</span>
          <button class="table-action" :disabled="danmakuPage + 1 >= danmakuTotalPages" @click="loadDanmaku(danmakuPage + 1)">下一页</button>
        </div>
      </section>

      <section v-else class="admin-panel">
        <div class="panel-heading"><h2>审计日志</h2><span>第 {{ auditPage + 1 }} 页</span></div>
        <div class="table-wrap">
          <table>
            <thead><tr><th>时间</th><th>操作人</th><th>操作</th><th>目标</th><th>详情</th></tr></thead>
            <tbody>
              <tr v-for="log in auditLogs" :key="log.id">
                <td>{{ formatTime(log.createTime) }}</td>
                <td>{{ log.actorName }}</td>
                <td>{{ actionText(log.action) }}</td>
                <td>{{ log.targetType }} #{{ log.targetId }}</td>
                <td class="comment-cell">{{ log.detail }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="auditTotalPages > 1" class="pager">
          <button class="table-action" :disabled="auditPage === 0" @click="loadAudit(auditPage - 1)">上一页</button>
          <span>第 {{ auditPage + 1 }} / {{ auditTotalPages }} 页</span>
          <button class="table-action" :disabled="auditPage + 1 >= auditTotalPages" @click="loadAudit(auditPage + 1)">下一页</button>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
.admin-page { width: min(1240px, calc(100% - 48px)); margin: 32px auto 64px; }
.admin-header { display: flex; align-items: flex-end; justify-content: space-between; gap: 24px; padding-bottom: 26px; border-bottom: 1px solid #e5e5e5; }
.eyebrow { margin: 0 0 8px; color: #606060; font-size: .75rem; font-weight: 800; letter-spacing: .14em; }
.admin-header h1 { margin: 0; font-size: 2rem; letter-spacing: -.04em; }
.admin-header p:last-child { margin: 8px 0 0; color: #606060; }
.admin-tabs { margin: 20px 0 24px; display: flex; gap: 6px; overflow-x: auto; }
.admin-tabs button { min-height: 40px; padding: 0 18px; border: 0; border-radius: 20px; background: #f2f2f2; font-weight: 650; white-space: nowrap; }
.admin-tabs button.active { color: #fff; background: #0f0f0f; }
.admin-error { margin-bottom: 20px; }
.stats-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 16px; }
.stat-card { min-height: 170px; padding: 22px; display: flex; flex-direction: column; border: 1px solid #e5e5e5; border-radius: 14px; }
.stat-card span { color: #606060; font-size: .9rem; }
.stat-card strong { margin: 18px 0 auto; font-size: 2.6rem; letter-spacing: -.05em; }
.stat-card small { color: #606060; font-size: .82rem; }
.admin-panel { border: 1px solid #e5e5e5; border-radius: 14px; overflow: hidden; }
.panel-heading { padding: 18px 20px; display: flex; align-items: center; justify-content: space-between; border-bottom: 1px solid #e5e5e5; }
.panel-heading h2 { margin: 0; font-size: 1.1rem; }
.panel-heading span { color: #606060; font-size: .85rem; }
.table-wrap { overflow-x: auto; }
table { width: 100%; border-collapse: collapse; text-align: left; }
th, td { padding: 15px 18px; border-bottom: 1px solid #eee; vertical-align: middle; font-size: .9rem; }
th { color: #606060; background: #fafafa; font-size: .78rem; font-weight: 700; }
tbody tr:last-child td { border-bottom: 0; }
td small { margin-top: 5px; display: block; color: #606060; font-size: .78rem; }
.item-link { font-weight: 650; }
.item-link:hover { text-decoration: underline; }
.role-badge, .status-badge { display: inline-flex; align-items: center; min-height: 25px; padding: 0 9px; border-radius: 13px; background: #f2f2f2; font-size: .72rem; font-weight: 750; }
.role-badge.admin { color: #fff; background: #0f0f0f; }
.status-badge.ok { color: #137a4b; background: #e9f8f0; }
.status-badge.pending { color: #8a5a00; background: #fff7e6; }
.status-badge.off { color: #a13a32; background: #fff0ee; }
.table-action { padding: 6px 10px; border: 0; border-radius: 7px; background: #f2f2f2; font-size: .8rem; font-weight: 650; }
.table-action:hover { background: #e5e5e5; }
.table-action:disabled { opacity: .38; cursor: not-allowed; }
.table-action.danger { color: #b3261e; background: #fff0ee; }
.action-group { display: flex; gap: 7px; }
.comment-cell { max-width: 340px; line-height: 1.45; }
.create-row { display: flex; gap: 8px; align-items: center; }
.create-row input { width: 180px; padding: 7px 10px; border: 1px solid #d8dadd; border-radius: 8px; }
.inline-input { width: 100%; max-width: 190px; padding: 7px 9px; border: 1px solid #d8dadd; border-radius: 8px; }
.inline-input.narrow { max-width: 90px; }
.pager { display: flex; align-items: center; justify-content: center; gap: 16px; padding: 16px; color: #606060; font-size: .85rem; }
@media (max-width: 680px) {
  .admin-page { width: calc(100% - 24px); margin-top: 22px; }
  .admin-header { align-items: flex-start; flex-direction: column; }
  th, td { padding: 13px 14px; }
}
</style>
