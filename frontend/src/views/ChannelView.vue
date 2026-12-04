<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api, { errorMessage } from '../api'
import { auth } from '../auth'

const route = useRoute()
const router = useRouter()
const profile = ref(null)
const videos = ref([])
const loading = ref(true)
const error = ref('')
const actionError = ref('')
const followBusy = ref(false)
const page = ref(0)
const totalPages = ref(0)
const totalElements = ref(0)

async function load() {
  loading.value = true
  error.value = ''
  page.value = 0
  try {
    const [profileResponse, videosResponse] = await Promise.all([
      api.get(`/users/${route.params.id}`),
      api.get(`/users/${route.params.id}/videos`, { params: { page: 0, size: 12 } })
    ])
    profile.value = profileResponse.data
    applyVideos(videosResponse.data)
  } catch (exception) {
    profile.value = null
    error.value = errorMessage(exception)
  } finally {
    loading.value = false
  }
}

function applyVideos(data) {
  videos.value = data.content
  page.value = data.page
  totalPages.value = data.totalPages
  totalElements.value = data.totalElements
}

async function loadVideos(nextPage) {
  actionError.value = ''
  try {
    const { data } = await api.get(`/users/${route.params.id}/videos`, { params: { page: nextPage, size: 12 } })
    applyVideos(data)
  } catch (exception) {
    actionError.value = errorMessage(exception)
  }
}

function changePage(nextPage) {
  page.value = nextPage
  loadVideos(nextPage)
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function requireLogin() {
  if (auth.token) return true
  router.push({ path: '/login', query: { redirect: route.fullPath } })
  return false
}

async function toggleFollow() {
  if (!requireLogin() || followBusy.value) return
  followBusy.value = true
  actionError.value = ''
  try {
    const { data } = await api.post(`/users/${route.params.id}/follow`)
    profile.value.following = data.following
    profile.value.followerCount = data.followerCount
  } catch (exception) {
    actionError.value = errorMessage(exception)
  } finally {
    followBusy.value = false
  }
}

function formatDate(value) {
  return value ? new Date(value).toLocaleDateString('zh-CN') : ''
}

function formatCount(value = 0) {
  if (value >= 10000) return `${(value / 10000).toFixed(value >= 100000 ? 0 : 1)}万`
  return String(value)
}

watch(() => route.params.id, () => {
  if (route.path.startsWith('/user/')) load()
})

onMounted(load)
</script>

<template>
  <div class="page channel-page">
    <div v-if="loading" class="empty">正在加载……</div>
    <p v-else-if="error" class="error">{{ error }}</p>

    <template v-else-if="profile">
      <section class="channel-banner card">
        <div class="big-avatar">
          <img v-if="profile.avatar" :src="profile.avatar" :alt="profile.nickname" />
          <template v-else>{{ profile.nickname.slice(0, 1) }}</template>
        </div>
        <div class="banner-copy">
          <h1>{{ profile.nickname }}</h1>
          <p class="muted">{{ profile.introduction || '这个人还没有填写个人简介' }}</p>
          <p class="muted stats">
            <span>{{ formatCount(profile.followerCount) }} 粉丝</span>
            <span>{{ formatCount(profile.followingCount)}} 关注</span>
            <span>{{ formatCount(profile.videoCount) }} 个视频</span>
            <span>{{ formatDate(profile.createTime) }} 加入</span>
          </p>
        </div>
        <div class="banner-actions">
          <RouterLink v-if="profile.self" class="secondary-button" to="/profile">管理个人资料</RouterLink>
          <button
            v-else-if="auth.user"
            class="follow-button"
            :class="{ followed: profile.following }"
            type="button"
            :disabled="followBusy"
            @click="toggleFollow"
          >{{ profile.following ? '已关注' : '+ 关注' }}</button>
          <RouterLink v-else class="follow-button" :to="{ path: '/login', query: { redirect: route.fullPath } }">+ 关注</RouterLink>
        </div>
      </section>

      <p v-if="actionError" class="error">{{ actionError }}</p>

      <div v-if="!videos.length" class="empty-state">
        <h2>这里还没有公开视频</h2>
        <p>TA 的视频通过审核后会展示在这里。</p>
      </div>

      <div v-else class="video-grid">
        <article v-for="video in videos" :key="video.id" class="video-card">
          <RouterLink class="cover" :to="`/video/${video.id}`">
            <img v-if="video.coverUrl" :src="video.coverUrl" :alt="video.title" />
            <div v-else class="cover-placeholder">
              <span class="placeholder-play"></span>
              <small>B站 Mini</small>
            </div>
            <span v-if="video.duration" class="duration">{{ Math.floor(video.duration / 60) }}:{{ String(video.duration % 60).padStart(2, '0') }}</span>
          </RouterLink>
          <div class="video-copy">
            <RouterLink :to="`/video/${video.id}`"><h2>{{ video.title }}</h2></RouterLink>
            <p>{{ formatCount(video.viewCount) }} 次观看 · {{ formatDate(video.createTime) }}</p>
          </div>
        </article>
      </div>

      <div v-if="totalPages > 1" class="pager">
        <button class="secondary-button" :disabled="page === 0" @click="changePage(page - 1)">上一页</button>
        <span>第 {{ page + 1 }} / {{ totalPages }} 页</span>
        <button class="secondary-button" :disabled="page + 1 >= totalPages" @click="changePage(page + 1)">下一页</button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.channel-page { width: min(1080px, calc(100% - 40px)); }
.channel-banner { display: flex; align-items: center; gap: 20px; padding: 26px; margin-bottom: 24px; }
.banner-copy { flex: 1; min-width: 0; }
.channel-banner h1 { margin: 0 0 6px; }
.banner-copy p { margin: 0 0 4px; }
.stats { display: flex; flex-wrap: wrap; gap: 16px; margin-top: 8px; }
.banner-actions { display: flex; gap: 10px; flex: 0 0 auto; }
.big-avatar { width: 76px; height: 76px; flex: 0 0 76px; display: grid; place-items: center; overflow: hidden; border-radius: 50%; color: #fff; background: #606060; font-size: 1.9rem; font-weight: 800; }
.big-avatar img { width: 100%; height: 100%; object-fit: cover; }
.follow-button { padding: 9px 20px; border: 1px solid #fb7299; border-radius: 999px; background: #fb7299; color: #fff; font-weight: 750; }
.follow-button.followed { background: #fff; color: #fb7299; }
.follow-button:disabled { opacity: .6; }
.video-copy h2 { margin: 6px 0; }
@media (max-width: 640px) {
  .channel-banner { flex-direction: column; align-items: flex-start; }
  .banner-actions { width: 100%; }
}
</style>
