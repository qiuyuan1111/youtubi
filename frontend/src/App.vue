<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api from './api'
import { auth, logout, updateUser } from './auth'

const route = useRoute()
const router = useRouter()
const search = ref(String(route.query.keyword || ''))
const sidebarOpen = ref(true)
const unreadCount = ref(0)
let unreadTimer = null
let sessionSyncGeneration = 0

const followingRouteActive = computed(() => route.path === '/' && route.query.feed === 'following' && Boolean(auth.user))
const homeRouteActive = computed(() => route.path === '/' && !followingRouteActive.value)

watch(() => route.query.keyword, (keyword) => {
  search.value = String(keyword || '')
})

watch(() => route.path, () => {
  refreshUnread()
})

function submitSearch() {
  router.push({ path: '/', query: search.value.trim() ? { keyword: search.value.trim() } : {} })
}

async function refreshUnread(expectedToken = auth.token) {
  if (!expectedToken || expectedToken !== auth.token) {
    unreadCount.value = 0
    return
  }
  try {
    const { data } = await api.get('/notifications/unread-count')
    if (auth.token === expectedToken) unreadCount.value = data.count
  } catch {
    if (auth.token === expectedToken) unreadCount.value = 0
  }
}

function handleUnreadRefresh() {
  refreshUnread()
}

function signOut() {
  logout()
  router.push('/')
}

function stopUnreadPolling() {
  if (unreadTimer) {
    clearInterval(unreadTimer)
    unreadTimer = null
  }
}

async function syncSessionAndPolling(token) {
  const generation = ++sessionSyncGeneration
  stopUnreadPolling()
  if (!token) {
    unreadCount.value = 0
    return
  }
  try {
    const { data } = await api.get('/users/me')
    if (generation !== sessionSyncGeneration || auth.token !== token) return
    updateUser(data)
  } catch {
    if (generation === sessionSyncGeneration && auth.token === token) logout()
    return
  }
  await refreshUnread(token)
  if (generation !== sessionSyncGeneration || auth.token !== token) return
  unreadTimer = setInterval(() => refreshUnread(token), 30000)
}

watch(() => auth.token, syncSessionAndPolling, { immediate: true })

onMounted(() => {
  window.addEventListener('bili-mini:unread-refresh', handleUnreadRefresh)
})

onUnmounted(() => {
  sessionSyncGeneration += 1
  stopUnreadPolling()
  window.removeEventListener('bili-mini:unread-refresh', handleUnreadRefresh)
})
</script>

<template>
  <header class="topbar">
    <div class="topbar-start">
      <button class="icon-button menu-button" type="button" aria-label="展开或收起导航" @click="sidebarOpen = !sidebarOpen">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 6h16M4 12h16M4 18h16" /></svg>
      </button>
      <RouterLink class="brand" to="/" aria-label="B站 Mini 首页">
        <span class="brand-mark" aria-hidden="true"><span></span></span>
        <span class="brand-name">B站 Mini</span>
      </RouterLink>
    </div>

    <form class="search-box" role="search" @submit.prevent="submitSearch">
      <input v-model="search" aria-label="搜索视频" placeholder="搜索" />
      <button type="submit" aria-label="提交搜索">
        <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="6.5" /><path d="m16 16 4 4" /></svg>
      </button>
    </form>

    <nav class="nav-actions" aria-label="账户导航">
      <RouterLink v-if="auth.user" class="icon-button bell-button" to="/notifications" aria-label="通知中心">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 9a6 6 0 0 1 12 0c0 4.5 1.6 5.6 2.2 6H3.8C4.4 14.6 6 13.5 6 9" /><path d="M10 19.5a2.3 2.3 0 0 0 4 0" /></svg>
        <span v-if="unreadCount > 0" class="bell-badge">{{ unreadCount > 99 ? '99+' : unreadCount }}</span>
      </RouterLink>
      <RouterLink class="create-button" to="/upload">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14" /></svg>
        <span>投稿</span>
      </RouterLink>
      <RouterLink v-if="auth.user" class="avatar-button" to="/profile" :aria-label="`${auth.user.nickname} 的个人中心`">
        <img v-if="auth.user.avatar" :src="auth.user.avatar" :alt="auth.user.nickname" />
        <template v-else>{{ auth.user.nickname.slice(0, 1) }}</template>
      </RouterLink>
      <RouterLink v-else class="login-button" to="/login">
        <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="3.5" /><path d="M5.5 20c.8-4 3-6 6.5-6s5.7 2 6.5 6" /></svg>
        登录
      </RouterLink>
    </nav>
  </header>

  <div class="app-shell" :class="{ 'sidebar-collapsed': !sidebarOpen }">
    <aside class="sidebar" aria-label="侧边导航">
      <nav class="side-nav">
        <RouterLink to="/" custom v-slot="{ href, navigate }">
          <a :href="href" class="side-link" :class="{ 'is-active': homeRouteActive }" :aria-current="homeRouteActive ? 'page' : undefined" @click="navigate">
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m3 11 9-8 9 8v9H7v-7h10v7" /></svg>
            <span>首页</span>
          </a>
        </RouterLink>
        <RouterLink
          v-if="auth.user"
          :to="{ path: '/', query: { feed: 'following' } }"
          custom
          v-slot="{ href, navigate }"
        >
          <a :href="href" class="side-link" :class="{ 'is-active': followingRouteActive }" :aria-current="followingRouteActive ? 'page' : undefined" @click="navigate">
            <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="5" width="18" height="14" rx="2" /><path d="m10 9 5 3-5 3z" /></svg>
            <span>关注</span>
          </a>
        </RouterLink>
        <RouterLink to="/upload" class="side-link">
          <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="5" width="14" height="14" rx="2" /><path d="m17 10 4-2v8l-4-2M10 9v6M7 12h6" /></svg>
          <span>发布视频</span>
        </RouterLink>
        <RouterLink v-if="auth.user" to="/notifications" class="side-link">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 9a6 6 0 0 1 12 0c0 4.5 1.6 5.6 2.2 6H3.8C4.4 14.6 6 13.5 6 9" /><path d="M10 19.5a2.3 2.3 0 0 0 4 0" /></svg>
          <span>通知中心</span>
          <span v-if="unreadCount > 0" class="side-badge">{{ unreadCount > 99 ? '99+' : unreadCount }}</span>
        </RouterLink>
        <RouterLink v-if="auth.user" to="/profile" class="side-link">
          <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="3.5" /><path d="M5.5 20c.8-4 3-6 6.5-6s5.7 2 6.5 6" /></svg>
          <span>个人中心</span>
        </RouterLink>
        <RouterLink v-if="auth.user?.role === 'ADMIN'" to="/admin" class="side-link">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z" /></svg>
          <span>管理后台</span>
        </RouterLink>
      </nav>

      <div class="sidebar-note">
        <p>登录后可发布视频、点赞、收藏与评论。</p>
        <RouterLink v-if="!auth.user" class="login-button" to="/login">登录</RouterLink>
        <button v-else class="side-logout" type="button" @click="signOut">退出登录</button>
      </div>

      <p class="sidebar-footer">B站 Mini<br />Java 课程项目</p>
    </aside>

    <main class="app-content">
      <RouterView />
    </main>
  </div>
</template>

<style scoped>
.bell-button { position: relative; }
.bell-badge, .side-badge {
  position: absolute; top: 2px; right: 2px; min-width: 18px; height: 18px;
  padding: 0 5px; display: grid; place-items: center; border-radius: 9px;
  background: #fb7299; color: #fff; font-size: .68rem; font-weight: 800; line-height: 1;
}
.side-link { position: relative; }
.side-badge { position: static; margin-left: auto; }
</style>
