<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api, { errorMessage } from '../api'
import { auth } from '../auth'

const route = useRoute()
const router = useRouter()
const categories = ref([])
const tags = ref([])
const videos = ref([])
const loading = ref(false)
const error = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalElements = ref(0)

const followingFeed = () => route.query.feed === 'following' && Boolean(auth.user)
const activeTag = computed(() => tags.value.find(tag => String(tag.id) === String(route.query.tagId)))
const isRecommend = computed(() => !followingFeed() && route.query.sort === 'recommend')

async function loadCategories() {
  const { data } = await api.get('/categories')
  categories.value = data
}

async function loadTags() {
  const { data } = await api.get('/tags')
  tags.value = data
}

async function loadVideos() {
  loading.value = true
  error.value = ''
  try {
    const isRecommend = route.query.sort === 'recommend'
    const params = followingFeed() || isRecommend ? {
      page: page.value,
      size: 12
    } : {
      page: page.value,
      size: 12,
      keyword: route.query.keyword || undefined,
      categoryId: route.query.categoryId || undefined,
      tagId: route.query.tagId || undefined,
      sort: route.query.sort || 'latest'
    }
    const url = followingFeed() ? '/feed/following' : isRecommend ? '/recommendations' : '/videos'
    const { data } = await api.get(url, { params })
    videos.value = data.content
    totalPages.value = data.totalPages
    totalElements.value = data.totalElements
  } catch (exception) {
    videos.value = []
    totalPages.value = 0
    totalElements.value = 0
    error.value = errorMessage(exception)
  } finally {
    loading.value = false
  }
}

function chooseTag(tagId) {
  page.value = 0
  const query = { ...route.query }
  delete query.feed
  if (query.sort === 'recommend') delete query.sort
  if (tagId) query.tagId = tagId
  else delete query.tagId
  router.push({ path: '/', query })
}

function chooseCategory(categoryId) {
  page.value = 0
  const query = { ...route.query }
  delete query.feed
  if (query.sort === 'recommend') delete query.sort
  if (categoryId) query.categoryId = categoryId
  else delete query.categoryId
  router.push({ path: '/', query })
}

function chooseSort(sort) {
  page.value = 0
  const query = { ...route.query }
  delete query.feed
  if (sort === 'recommend') {
    delete query.categoryId
    delete query.tagId
    delete query.keyword
    query.sort = 'recommend'
  } else if (sort === 'latest') {
    delete query.sort
  } else {
    query.sort = sort
  }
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

watch(
  () => [route.query.feed, Boolean(auth.user)],
  ([feed, signedIn]) => {
    if (feed !== 'following' || signedIn) return
    const query = { ...route.query }
    delete query.feed
    router.replace({ path: '/', query })
  },
  { immediate: true }
)

onMounted(async () => {
  try {
    await Promise.all([loadCategories(), loadTags(), loadVideos()])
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

    <div v-if="!followingFeed()" class="tag-filter-strip" aria-label="视频标签">
      <span class="filter-label">标签</span>
      <button class="tag-filter" :class="{ active: !route.query.tagId }" @click="chooseTag(null)">全部</button>
      <button
        v-for="tag in tags"
        :key="tag.id"
        class="tag-filter"
        :class="{ active: String(tag.id) === String(route.query.tagId) }"
        @click="chooseTag(tag.id)"
      >#{{ tag.name }}</button>
    </div>

    <section class="feed">
      <div class="feed-heading">
        <div>
          <h1>{{ followingFeed() ? '关注动态' : route.query.keyword ? `“${route.query.keyword}”的搜索结果` : activeTag ? `#${activeTag.name}` : route.query.sort === 'recommend' ? '为你推荐' : route.query.sort === 'views' ? '最多播放' : '最新发布' }}</h1>
          <p v-if="route.query.keyword">为你找到 {{ totalElements }} 个相关视频</p>
        </div>
        <div v-if="!followingFeed()" class="sort-tabs" aria-label="视频排序方式">
          <button :class="{ active: route.query.sort === 'recommend' }" @click="chooseSort('recommend')">为你推荐</button>
          <button :class="{ active: !route.query.sort || route.query.sort === 'latest' }" @click="chooseSort('latest')">最新发布</button>
          <button :class="{ active: route.query.sort === 'views' }" @click="chooseSort('views')">最多播放</button>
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
        <h2>{{ followingFeed() ? '暂时没有关注动态' : route.query.keyword ? '没有找到相关视频' : route.query.sort === 'recommend' ? '暂时没有可推荐的视频' : '这里还没有视频' }}</h2>
        <p>{{ followingFeed() ? '关注感兴趣的创作者后，他们的新视频会出现在这里。' : route.query.keyword ? '换一个关键词试试看。' : '发布第一个视频，让首页丰富起来。' }}</p>
        <RouterLink v-if="!followingFeed() && !route.query.keyword" class="primary-button" to="/upload">发布视频</RouterLink>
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
              <span v-if="isRecommend && video.reason" class="reason-chip">{{ video.reason }}</span>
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
.tag-filter-strip { min-height: 48px; padding: 6px 24px 8px; display: flex; align-items: center; gap: 8px; overflow-x: auto; scrollbar-width: none; border-top: 1px solid #f0f0f0; background: #fff; }
.tag-filter-strip::-webkit-scrollbar { display: none; }
.filter-label { flex: 0 0 auto; color: #757575; font-size: .86rem; font-weight: 700; }
.tag-filter { flex: 0 0 auto; min-height: 32px; padding: 0 11px; border: 1px solid transparent; border-radius: 16px; color: #606060; background: #f5f5f5; font-size: .84rem; }
.tag-filter:hover { background: #e9e9e9; }
.tag-filter.active { border-color: #fb7299; color: #c42d56; background: #fff0f5; font-weight: 700; }
.reason-chip { align-self: flex-start; display: inline-block; padding: 2px 8px; border-radius: 10px; color: #c42d56; background: #fff0f5; font-size: .74rem; font-weight: 700; }
@media (max-width: 640px) { .tag-filter-strip { padding-inline: 12px; } }
</style>
