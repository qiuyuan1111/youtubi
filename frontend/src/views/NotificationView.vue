<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import api, { errorMessage } from '../api'

const router = useRouter()
const notifications = ref([])
const page = ref(0)
const totalPages = ref(0)
const loading = ref(true)
const error = ref('')
const actionError = ref('')
const markingAll = ref(false)

async function load(nextPage = 0) {
  loading.value = true
  error.value = ''
  try {
    const { data } = await api.get('/notifications', { params: { page: nextPage, size: 15 } })
    notifications.value = data.content
    page.value = data.page
    totalPages.value = data.totalPages
  } catch (exception) {
    notifications.value = []
    totalPages.value = 0
    error.value = errorMessage(exception)
  } finally {
    loading.value = false
  }
}

async function open(item) {
  actionError.value = ''
  try {
    if (!item.isRead) {
      await api.patch(`/notifications/${item.id}/read`)
      window.dispatchEvent(new Event('bili-mini:unread-refresh'))
    }
  } catch {
    // 已读失败也允许跳转
  }
  if (item.targetType === 'VIDEO') router.push(`/video/${item.targetId}`)
  else if (item.targetType === 'USER') router.push(`/user/${item.targetId}`)
  else load(page.value)
}

async function markAllRead() {
  markingAll.value = true
  actionError.value = ''
  try {
    await api.patch('/notifications/read-all')
    await load(page.value)
    window.dispatchEvent(new Event('bili-mini:unread-refresh'))
  } catch (exception) {
    actionError.value = errorMessage(exception)
  } finally {
    markingAll.value = false
  }
}

function changePage(nextPage) {
  page.value = nextPage
  load(nextPage)
}

function typeText(type) {
  return type === 'FOLLOW' ? '关注' : type === 'REPLY' ? '回复' : type === 'REVIEW' ? '审核' : '评论'
}

function formatTime(value) {
  return value ? new Date(value).toLocaleString('zh-CN') : ''
}

onMounted(load)
</script>

<template>
  <div class="page notification-page">
    <div class="page-head">
      <h1>通知中心</h1>
      <button class="secondary-button" type="button" :disabled="markingAll" @click="markAllRead">
        {{ markingAll ? '处理中……' : '全部标记已读' }}
      </button>
    </div>

    <p v-if="error" class="error">{{ error }}</p>
    <div v-if="loading" class="empty">正在加载……</div>
    <div v-else-if="!error && !notifications.length" class="empty">暂时没有新通知。</div>

    <div v-else class="notification-list">
      <button
        v-for="item in notifications"
        :key="item.id"
        class="notification-item card"
        :class="{ unread: !item.isRead }"
        type="button"
        @click="open(item)"
      >
        <span class="dot" aria-hidden="true"></span>
        <div class="avatar">
          <img v-if="item.actorAvatar" :src="item.actorAvatar" :alt="item.actorNickname" />
          <template v-else>{{ (item.actorNickname || '系').slice(0, 1) }}</template>
        </div>
        <div class="item-body">
          <p><span class="type-tag">{{ typeText(item.type) }}</span>{{ item.content }}</p>
          <time>{{ formatTime(item.createTime) }}</time>
        </div>
        <span class="go" aria-hidden="true">→</span>
      </button>
    </div>

    <p v-if="actionError" class="error">{{ actionError }}</p>

    <div v-if="totalPages > 1" class="pager">
      <button class="secondary-button" :disabled="page === 0" @click="changePage(page - 1)">上一页</button>
      <span>第 {{ page + 1 }} / {{ totalPages }} 页</span>
      <button class="secondary-button" :disabled="page + 1 >= totalPages" @click="changePage(page + 1)">下一页</button>
    </div>
  </div>
</template>

<style scoped>
.notification-page { width: min(760px, calc(100% - 40px)); }
.page-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 18px; }
.page-head h1 { margin: 0; }
.notification-list { display: grid; gap: 10px; }
.notification-item { display: flex; align-items: center; gap: 14px; padding: 14px 16px; text-align: left; cursor: pointer; width: 100%; }
.notification-item .dot { flex: 0 0 8px; width: 8px; height: 8px; border-radius: 50%; background: transparent; }
.notification-item.unread .dot { background: #fb7299; }
.notification-item.unread .item-body p { font-weight: 750; }
.avatar { flex: 0 0 40px; width: 40px; height: 40px; display: grid; place-items: center; border-radius: 50%; overflow: hidden; color: #fff; background: #606060; font-weight: 800; }
.avatar img { width: 100%; height: 100%; object-fit: cover; }
.item-body { flex: 1; min-width: 0; }
.item-body p { margin: 0 0 4px; line-height: 1.5; overflow-wrap: anywhere; }
.item-body time { color: #9499a0; font-size: .8rem; }
.type-tag { display: inline-block; margin-right: 8px; padding: 1px 8px; border-radius: 10px; background: #f2f3f5; color: #61666d; font-size: .74rem; font-weight: 750; }
.go { color: #9499a0; flex: 0 0 auto; }
</style>
