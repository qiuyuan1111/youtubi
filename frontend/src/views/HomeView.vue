<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api, { errorMessage } from '../api'
import { auth } from '../auth'

const route = useRoute()
const router = useRouter()
const categories = ref([])
const videos = ref([])
const loading = ref(false)
const error = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalElements = ref(0)

const followingFeed = () => route.query.feed === 'following' && Boolean(auth.user)

async function loadCategories() {
  const { data } = await api.get('/categories')
  categories.value = data
}

async function loadVideos() {
  loading.value = true
  error.value = ''
  try {
    const params = {
      page: page.value,
      size: 12,
      keyword: route.query.keyword || undefined,
      categoryId: route.query.categoryId || undefined,
      sort: route.query.sort || 'latest'
    }
    const url = followingFeed() ? '/feed/following' : '/videos'
    const { data } = await api.get(url, { params })
    videos.value = data.content
    totalPages.value = data.totalPages
    totalElements.value = data.totalElements
  } catch (exception) {
    error.value = errorMessage(exception)
  } finally {
    loading.value = false
  }
}

function chooseCategory(categoryId) {
  page.value = 0
  const query = { ...route.query }
  if (categoryId) query.categoryId = categoryId
  else delete query.categoryId
  router.push({ path: '/', query })
}

function chooseSort(sort) {
  page.value = 0
  const query = { ...route.query }
  if (sort === 'latest') delete query.sort
  else query.sort = sort
  router.push({ path: '/', query })
}

function chooseFeed(feed) {
  page.value = 0
  const query = { ...route.query }
  if (feed === 'following') query.feed = 'following'
  else delete query.feed
  router.push({ path: '/', query })
}

function changePage(nextPage) {
  page.value = nextPage
  loadVideos()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function formatDate(value) {
  return value ? new Date(value).toLocaleDateString('zh-CN') : ''
}

function formatCount(value = 0) {
  if (value >= 10000) return `${(value / 10000).toFixed(value >= 100000 ? 0 : 1)}万`
  return String(value)
}

watch(() => route.query, () => {
  page.value = 0
  loadVideos()
}, { deep: true })

onMounted(async () => {
  try {
    await Promise.all([loadCategories(), loadVideos()])
  } catch (exception) {
    error.value = errorMessage(exception)
  }
})
</script>

<template>
  <div class="home-page">
    <div v-if="!followingFeed()" class="category-strip" aria-label="视频分类">
      <button class="chip" :class="{ active: !route.query.categoryId }" @click="chooseCategory(null)">全部</button>
      <button
        v-for="category in categories"
        :key="category.id"
        class="chip"
        :class="{ active: String(category.id) === String(route.query.categoryId) }"
        @click="chooseCategory(category.id)"
      >{{ category.name }}</button>
    </div>

    <section class="feed">
      <div class="feed-heading">
        <div>
          <h1>{{ route.query.keyword ? `“${route.query.keyword}”的搜索结果` : followingFeed() ? '关注动态' : '推荐' }}</h1>
          <p v-if="route.query.keyword">为你找到 {{ totalElements }} 个相关视频</p>
        </div>
        <div class="sort-tabs" aria-label="信息流与排序方式">
          <button :class="{ active: !followingFeed() }" @click="chooseFeed('all')">推荐</button>
          <button v-if="auth.user" :class="{ active: followingFeed() }" @click="chooseFeed('following')">关注</button>
          <template v-if="!followingFeed()">
            <button :class="{ active: !route.query.sort || route.query.sort === 'latest' }" @click="chooseSort('latest')">最新发布</button>
            <button :class="{ active: route.query.sort === 'views' }" @click="chooseSort('views')">最多播放</button>
          </template>
        </div>
      </div>

      <p v-if="error" class="error">{{ error }}</p>

      <div v-if="loading" class="video-grid" aria-label="正在加载视频">
        <article v-for="index in 8" :key="index" class="video-card skeleton-card">
          <div class="cover skeleton"></div>
          <div class="video-info">
            <div class="channel-avatar skeleton"></div>
            <div class="video-copy">
              <div class="skeleton skeleton-line long"></div>
              <div class="skeleton skeleton-line short"></div>
            </div>
          </div>
        </article>
      </div>

      <div v-else-if="!videos.length" class="empty-state">
        <div class="empty-illustration" aria-hidden="true">
          <svg viewBox="0 0 96 96"><rect x="15" y="22" width="66" height="48" rx="8" /><path d="m43 38 18 10-18 10zM32 78h32" /></svg>
        </div>
        <h2>{{ route.query.keyword ? '没有找到相关视频' : '这里还没有视频' }}</h2>
        <p>{{ route.query.keyword ? '换一个关键词试试看。' : '发布第一个视频，让首页丰富起来。' }}</p>
        <RouterLink v-if="!route.query.keyword" class="primary-button" to="/upload">发布视频</RouterLink>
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
          <div class="video-info">
            <div class="channel-avatar">
              <img v-if="video.authorAvatar" :src="video.authorAvatar" :alt="video.authorName" />
              <template v-else>{{ (video.authorName || 'B').slice(0, 1) }}</template>
            </div>
            <div class="video-copy">
              <RouterLink :to="`/video/${video.id}`"><h2>{{ video.title }}</h2></RouterLink>
              <RouterLink class="channel-name" :to="`/user/${video.authorId}`">{{ video.authorName }}</RouterLink>
              <p>{{ formatCount(video.viewCount) }} 次观看 · {{ formatDate(video.createTime) }}</p>
            </div>
          </div>
        </article>
      </div>

      <div v-if="totalPages > 1" class="pager">
        <button class="secondary-button" :disabled="page === 0" @click="changePage(page - 1)">上一页</button>
        <span>第 {{ page + 1 }} / {{ totalPages }} 页</span>
        <button class="secondary-button" :disabled="page + 1 >= totalPages" @click="changePage(page + 1)">下一页</button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.feed-heading { align-items: flex-start; }
.sort-tabs { display: flex; gap: 8px; flex: 0 0 auto; }
.sort-tabs button { min-height: 34px; padding: 0 14px; border: 0; border-radius: 17px; background: #f2f2f2; color: #606060; font-size: .85rem; font-weight: 650; }
.sort-tabs button.active { color: #fff; background: #0f0f0f; }
</style>
