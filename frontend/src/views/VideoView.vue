<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api, { errorMessage } from '../api'
import { auth } from '../auth'

const route = useRoute()
const router = useRouter()
const video = ref(null)
const comments = ref([])
const commentText = ref('')
const loading = ref(true)
const error = ref('')
const actionError = ref('')
const player = ref(null)
const likeBusy = ref(false)
const favoriteBusy = ref(false)
const commentBusy = ref(false)
const commentsPage = ref(0)
const commentsTotalPages = ref(0)
let lastProgress = 0

const isOwner = computed(() => Boolean(auth.user && video.value && auth.user.id === video.value.authorId))
const canEdit = computed(() => isOwner.value || auth.user?.role === 'ADMIN')
const statusText = computed(() => {
  if (!video.value) return ''
  if (video.value.status === 0) return '视频正在审核中，仅自己和管理员可见。'
  if (video.value.status === 2) return '该视频已下架，仅自己和管理员可见。'
  return ''
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [videoResponse, commentsResponse] = await Promise.all([
      api.get(`/videos/${route.params.id}`),
      api.get(`/videos/${route.params.id}/comments`, { params: { page: 0, size: 10 } })
    ])
    video.value = videoResponse.data
    applyComments(commentsResponse.data)
  } catch (exception) {
    error.value = errorMessage(exception)
  } finally {
    loading.value = false
  }
}

function applyComments(data) {
  comments.value = data.content
  commentsPage.value = data.page
  commentsTotalPages.value = data.totalPages
  if (video.value) video.value.commentCount = data.totalElements
}

async function loadComments(page) {
  actionError.value = ''
  try {
    const { data } = await api.get(`/videos/${route.params.id}/comments`, { params: { page, size: 10 } })
    applyComments(data)
  } catch (exception) {
    actionError.value = errorMessage(exception)
  }
}

function requireLogin() {
  if (auth.token) return true
  router.push({ path: '/login', query: { redirect: route.fullPath } })
  return false
}

async function toggleLike() {
  if (!requireLogin() || likeBusy.value) return
  likeBusy.value = true
  actionError.value = ''
  try {
    const { data } = await api.post(`/videos/${video.value.id}/like`)
    video.value.liked = data.liked
    video.value.likeCount = data.likeCount
  } catch (exception) {
    actionError.value = errorMessage(exception)
  } finally {
    likeBusy.value = false
  }
}

async function toggleFavorite() {
  if (!requireLogin() || favoriteBusy.value) return
  favoriteBusy.value = true
  actionError.value = ''
  try {
    const { data } = await api.post(`/videos/${video.value.id}/favorite`)
    video.value.favorited = data.favorited
    video.value.favoriteCount = data.favoriteCount
  } catch (exception) {
    actionError.value = errorMessage(exception)
  } finally {
    favoriteBusy.value = false
  }
}

async function addComment() {
  if (!requireLogin() || !commentText.value.trim() || commentBusy.value) return
  commentBusy.value = true
  actionError.value = ''
  try {
    await api.post(`/videos/${video.value.id}/comments`, { content: commentText.value.trim() })
    commentText.value = ''
    await loadComments(0)
  } catch (exception) {
    actionError.value = errorMessage(exception)
  } finally {
    commentBusy.value = false
  }
}

async function removeComment(comment) {
  if (!confirm('确认删除这条评论吗？')) return
  actionError.value = ''
  try {
    await api.delete(`/videos/${route.params.id}/comments/${comment.id}`)
    const nextPage = comments.value.length === 1 && commentsPage.value > 0
      ? commentsPage.value - 1
      : commentsPage.value
    await loadComments(nextPage)
  } catch (exception) {
    actionError.value = errorMessage(exception)
  }
}

function canDeleteComment(comment) {
  return Boolean(auth.user && (auth.user.id === comment.userId || auth.user.role === 'ADMIN'))
}

function rememberProgress() {
  if (!auth.token || !player.value || !video.value) return
  const progress = Math.floor(player.value.currentTime || 0)
  if (Math.abs(progress - lastProgress) < 3) return
  lastProgress = progress
  api.post(`/videos/${video.value.id}/progress`, { progress }).catch(() => {})
}

function resumeProgress() {
  if (!video.value || !player.value) return
  const progress = Number(video.value.progress || 0)
  const duration = player.value.duration
  if (!Number.isFinite(duration) || progress <= 2 || progress >= duration - 5) return
  player.value.currentTime = progress
  lastProgress = Math.floor(progress)
}

function formatTime(value) {
  return value ? new Date(value).toLocaleString('zh-CN') : ''
}

onMounted(load)
onUnmounted(rememberProgress)
</script>

<template>
  <div class="page video-page">
    <div v-if="loading" class="empty">正在加载视频……</div>
    <p v-else-if="error" class="error">{{ error }}</p>

    <template v-else-if="video">
      <p v-if="statusText" class="notice">{{ statusText }}</p>

      <section class="video-main">
        <div class="player-shell">
          <video ref="player" :src="video.videoUrl" controls playsinline @loadedmetadata="resumeProgress" @pause="rememberProgress"></video>
        </div>
        <div class="title-row">
          <h1>{{ video.title }}</h1>
          <RouterLink v-if="canEdit" class="secondary-button" :to="`/video/${video.id}/edit`">编辑</RouterLink>
        </div>
        <div class="video-meta">
          <span>{{ video.viewCount }} 次播放</span>
          <span>{{ formatTime(video.createTime) }}</span>
          <span>{{ video.categoryName }}</span>
        </div>

        <div class="actions">
          <button class="secondary-button" :class="{ active: video.liked }" :disabled="likeBusy || video.status !== 1" @click="toggleLike">
            {{ video.liked ? '已点赞' : '点赞' }} {{ video.likeCount }}
          </button>
          <button class="secondary-button" :class="{ active: video.favorited }" :disabled="favoriteBusy || video.status !== 1" @click="toggleFavorite">
            {{ video.favorited ? '已收藏' : '收藏' }} {{ video.favoriteCount }}
          </button>
        </div>

        <p v-if="actionError" class="error">{{ actionError }}</p>

        <div class="card description">
          <div class="author-row">
            <div class="avatar small">
              <img v-if="video.authorAvatar" :src="video.authorAvatar" :alt="video.authorName" />
              <template v-else>{{ video.authorName.slice(0, 1) }}</template>
            </div>
            <strong>{{ video.authorName }}</strong>
          </div>
          <p>{{ video.description || '作者暂未填写视频简介。' }}</p>
        </div>

        <section class="comments">
          <div class="section-title"><h2>{{ video.commentCount }} 条评论</h2></div>
          <form class="comment-form" @submit.prevent="addComment">
            <textarea v-model="commentText" maxlength="500" :placeholder="auth.user ? '友善交流，分享你的看法' : '登录后参与评论'"></textarea>
            <button class="primary-button" type="submit" :disabled="commentBusy || video.status !== 1">发表评论</button>
          </form>

          <div v-if="!comments.length" class="empty">还没有评论，来发表第一条评论吧。</div>
          <article v-for="comment in comments" :key="comment.id" class="comment-item">
            <div class="avatar">
              <img v-if="comment.avatar" :src="comment.avatar" :alt="comment.nickname" />
              <template v-else>{{ comment.nickname.slice(0, 1) }}</template>
            </div>
            <div class="comment-body">
              <strong>{{ comment.nickname }}</strong>
              <p>{{ comment.content }}</p>
              <div class="comment-footer">
                <time>{{ formatTime(comment.createTime) }}</time>
                <button v-if="canDeleteComment(comment)" class="link-button danger" type="button" @click="removeComment(comment)">删除</button>
              </div>
            </div>
          </article>

          <div v-if="commentsTotalPages > 1" class="pager">
            <button class="secondary-button" :disabled="commentsPage === 0" @click="loadComments(commentsPage - 1)">上一页</button>
            <span>第 {{ commentsPage + 1 }} / {{ commentsTotalPages }} 页</span>
            <button class="secondary-button" :disabled="commentsPage + 1 >= commentsTotalPages" @click="loadComments(commentsPage + 1)">下一页</button>
          </div>
        </section>
      </section>
    </template>
  </div>
</template>

<style scoped>
.video-page { width: min(1080px, calc(100% - 40px)); }
.notice { margin-bottom: 18px; padding: 12px 16px; border-radius: 10px; color: #8a5a00; background: #fff7e6; }
.player-shell { overflow: hidden; border-radius: 16px; background: #000; box-shadow: 0 18px 44px rgba(0,0,0,.16); }
.player-shell video { display: block; width: 100%; max-height: 68vh; aspect-ratio: 16 / 9; }
.title-row { margin: 24px 0 10px; display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.title-row h1 { margin: 0; font-size: clamp(1.4rem, 3vw, 2rem); }
.video-meta { display: flex; flex-wrap: wrap; gap: 16px; color: #9499a0; }
.actions { display: flex; gap: 12px; margin: 22px 0; }
.actions button:disabled { opacity: .5; cursor: not-allowed; }
.description { line-height: 1.8; }
.description p { margin-bottom: 0; white-space: pre-wrap; }
.author-row { display: flex; align-items: center; gap: 10px; margin-bottom: 10px; }
.comment-form { display: flex; gap: 12px; margin-bottom: 24px; }
.comment-form textarea { flex: 1; min-height: 82px; padding: 13px; resize: vertical; border: 1px solid #d8dadd; border-radius: 11px; }
.comment-item { display: flex; gap: 14px; padding: 20px 0; border-bottom: 1px solid #e8e9ec; }
.avatar { flex: 0 0 42px; width: 42px; height: 42px; display: grid; place-items: center; border-radius: 50%; overflow: hidden; color: #fff; background: #606060; font-weight: 800; }
.avatar.small { flex-basis: 30px; width: 30px; height: 30px; font-size: .8rem; }
.avatar img { width: 100%; height: 100%; object-fit: cover; }
.comment-body { min-width: 0; }
.comment-item p { margin: 8px 0; line-height: 1.7; white-space: pre-wrap; }
.comment-footer { display: flex; align-items: center; gap: 14px; }
.comment-item time { color: #9499a0; font-size: .82rem; }
.link-button { padding: 0; border: 0; background: none; font-size: .82rem; }
.link-button.danger { color: #c42d56; }
@media (max-width: 640px) { .comment-form { flex-direction: column; } }
</style>
