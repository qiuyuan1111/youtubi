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

const danmakuEnabled = ref(true)
const danmakuList = ref([])
const danmakuText = ref('')
const danmakuColor = ref(0xFFFFFF)
const danmakuBusy = ref(false)
const activeDanmaku = ref([])
const videoPlaying = ref(false)
const DANMAKU_COLORS = [
  { value: 0xFFFFFF, label: '白色' },
  { value: 0xFB7299, label: '粉色' },
  { value: 0x4C9BF5, label: '蓝色' },
  { value: 0x2ECC71, label: '绿色' },
  { value: 0xFFD700, label: '金色' },
  { value: 0xFF8C00, label: '橙色' }
]
const emittedDanmaku = new Set()
const danmakuTimers = new Set()
let trackIndex = 0
let lastDanmakuTime = 0
let mediaPoll = null

const isOwner = computed(() => Boolean(auth.user && video.value && auth.user.id === video.value.authorId))
const canEdit = computed(() => isOwner.value || auth.user?.role === 'ADMIN')
const statusText = computed(() => {
  if (!video.value) return ''
  if (video.value.status === 0) return '视频正在审核中，仅自己和管理员可见。'
  if (video.value.status === 2) return '该视频已下架，仅自己和管理员可见。'
  if (video.value.mediaStatus === 0 || video.value.mediaStatus === 1) return '视频正在后台处理，稍后会自动刷新播放地址。'
  if (video.value.mediaStatus === 3) return `媒体处理未完成：${video.value.mediaError || '已回退为原始视频'}`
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
    loadDanmaku()
    startMediaPolling()
  } catch (exception) {
    error.value = errorMessage(exception)
  } finally {
    loading.value = false
  }
}

async function loadDanmaku() {
  try {
    const { data } = await api.get(`/videos/${route.params.id}/danmaku`, {
      params: { start: 0, end: 86400 }
    })
    danmakuList.value = data
  } catch {
    danmakuList.value = []
  }
}

function startMediaPolling() {
  stopMediaPolling()
  if (!video.value || (video.value.mediaStatus !== 0 && video.value.mediaStatus !== 1)) return
  mediaPoll = setInterval(async () => {
    try {
      const { data } = await api.get(`/videos/${video.value.id}/media`)
      video.value = { ...video.value, ...data }
      if (data.mediaStatus === 2 || data.mediaStatus === 3) stopMediaPolling()
    } catch {
      stopMediaPolling()
    }
  }, 4000)
}

function stopMediaPolling() {
  if (mediaPoll) {
    clearInterval(mediaPoll)
    mediaPoll = null
  }
}

function syncDanmaku() {
  if (!player.value || !danmakuEnabled.value) return
  const time = player.value.currentTime || 0
  if (Math.abs(time - lastDanmakuTime) > 1.5) {
    clearActiveDanmaku()
    emittedDanmaku.clear()
    danmakuList.value.forEach(item => {
      if (item.time < time - 1) emittedDanmaku.add(item.id)
    })
  }
  lastDanmakuTime = time
  for (const item of danmakuList.value) {
    if (emittedDanmaku.has(item.id)) continue
    if (item.time >= time - 0.4 && item.time <= time + 0.4) {
      emittedDanmaku.add(item.id)
      emitDanmaku(item)
    }
  }
}

function emitDanmaku(item) {
  const track = trackIndex++ % 6
  const entry = { ...item, track, uid: `${item.id}-${Date.now()}-${trackIndex}` }
  activeDanmaku.value.push(entry)
  const timer = setTimeout(() => {
    activeDanmaku.value = activeDanmaku.value.filter(current => current.uid !== entry.uid)
    danmakuTimers.delete(timer)
  }, 9000)
  danmakuTimers.add(timer)
}

function clearActiveDanmaku() {
  danmakuTimers.forEach(timer => clearTimeout(timer))
  danmakuTimers.clear()
  activeDanmaku.value = []
  trackIndex = 0
}

function toggleDanmaku() {
  danmakuEnabled.value = !danmakuEnabled.value
  if (!danmakuEnabled.value) clearActiveDanmaku()
}

async function sendDanmaku() {
  if (!requireLogin() || danmakuBusy.value) return
  const content = danmakuText.value.trim()
  if (!content) return
  if (!player.value) {
    actionError.value = '视频尚未加载完成'
    return
  }
  danmakuBusy.value = true
  actionError.value = ''
  try {
    const time = Math.max(0, player.value.currentTime || 0)
    const { data } = await api.post(`/videos/${video.value.id}/danmaku`, {
      content,
      time,
      color: danmakuColor.value
    })
    danmakuText.value = ''
    danmakuList.value.push(data)
    emittedDanmaku.add(data.id)
    if (danmakuEnabled.value) emitDanmaku(data)
  } catch (exception) {
    actionError.value = errorMessage(exception)
  } finally {
    danmakuBusy.value = false
  }
}

function onPlay() {
  videoPlaying.value = true
}

function onPause() {
  videoPlaying.value = false
  rememberProgress()
}

function decorate(comment) {
  return {
    ...comment,
    replies: [],
    repliesPage: 0,
    repliesTotalPages: 0,
    repliesLoaded: false,
    repliesExpanded: false,
    repliesLoading: false,
    showReplyBox: false,
    replyText: '',
    replyBusy: false
  }
}

function decorateReply(reply) {
  return {
    ...reply,
    showReplyBox: false,
    replyText: '',
    replyBusy: false
  }
}

function applyComments(data) {
  comments.value = data.content.map(decorate)
  commentsPage.value = data.page
  commentsTotalPages.value = data.totalPages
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

async function loadReplies(comment, page, append = false) {
  comment.repliesLoading = true
  actionError.value = ''
  try {
    const { data } = await api.get(`/videos/${video.value.id}/comments/${comment.id}/replies`, {
      params: { page, size: 10 }
    })
    const incoming = data.content.map(decorateReply)
    comment.replies = append ? comment.replies.concat(incoming) : incoming
    comment.repliesPage = data.page
    comment.repliesTotalPages = data.totalPages
    comment.repliesLoaded = true
  } catch (exception) {
    actionError.value = errorMessage(exception)
  } finally {
    comment.repliesLoading = false
  }
}

async function toggleReplies(comment) {
  if (comment.repliesExpanded) {
    comment.repliesExpanded = false
    return
  }
  if (!comment.repliesLoaded) await loadReplies(comment, 0)
  comment.repliesExpanded = true
}

async function moreReplies(comment) {
  await loadReplies(comment, comment.repliesPage + 1, true)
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
    if (video.value) video.value.commentCount += 1
    await loadComments(0)
  } catch (exception) {
    actionError.value = errorMessage(exception)
  } finally {
    commentBusy.value = false
  }
}

async function submitReply(comment, target = comment) {
  if (!target.replyText.trim() || target.replyBusy) return
  target.replyBusy = true
  actionError.value = ''
  try {
    const { data } = await api.post(`/videos/${video.value.id}/comments`, {
      content: target.replyText.trim(),
      parentId: target.id
    })
    target.replyText = ''
    target.showReplyBox = false
    comment.replyCount = (comment.replyCount || 0) + 1
    if (video.value) video.value.commentCount += 1
    if (comment.repliesExpanded) {
      if (comment.replies.length >= comment.replyCount - 1) {
        comment.replies.push(decorateReply(data))
      } else {
        // 已展开但只加载了部分回复：重新拉取全部已加载页，保证新回复出现且顺序正确
        const end = Math.max(comment.repliesPage, comment.repliesTotalPages - 1)
        comment.replies = []
        for (let page = 0; page <= end; page++) {
          await loadReplies(comment, page, true)
        }
      }
    } else {
      comment.repliesExpanded = true
      await loadReplies(comment, 0)
    }
  } catch (exception) {
    actionError.value = errorMessage(exception)
  } finally {
    target.replyBusy = false
  }
}

async function removeComment(comment) {
  if (!confirm('删除后该评论及其所有回复都会被隐藏，确认删除吗？')) return
  actionError.value = ''
  try {
    const { data } = await api.delete(`/videos/${route.params.id}/comments/${comment.id}`)
    if (video.value && typeof data?.commentCount === 'number') {
      video.value.commentCount = data.commentCount
    }
    const nextPage = comments.value.length === 1 && commentsPage.value > 0
      ? commentsPage.value - 1
      : commentsPage.value
    await loadComments(nextPage)
  } catch (exception) {
    actionError.value = errorMessage(exception)
  }
}

function hiddenReplyIds(replies, rootId) {
  const ids = new Set([rootId])
  let changed = true
  while (changed) {
    changed = false
    for (const reply of replies) {
      if (!ids.has(reply.id) && reply.replyToCommentId && ids.has(reply.replyToCommentId)) {
        ids.add(reply.id)
        changed = true
      }
    }
  }
  return ids
}

async function removeReply(comment, reply) {
  if (!confirm('删除后该回复及其下级回复都会被隐藏，确认删除吗？')) return
  actionError.value = ''
  try {
    const { data } = await api.delete(`/videos/${route.params.id}/comments/${reply.id}`)
    if (video.value && typeof data?.commentCount === 'number') {
      video.value.commentCount = data.commentCount
    }
    if (typeof data?.replyCount === 'number') {
      comment.replyCount = data.replyCount
    }
    const hidden = hiddenReplyIds(comment.replies, reply.id)
    comment.replies = comment.replies.filter(item => !hidden.has(item.id))
    if (comment.repliesExpanded && comment.replies.length === 0) {
      // 当前页被删空：回退到上一页；首页也可能因后续回复前移而需要重载
      await loadReplies(comment, comment.repliesPage > 0 ? comment.repliesPage - 1 : 0)
    }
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
onUnmounted(() => {
  rememberProgress()
  stopMediaPolling()
  clearActiveDanmaku()
})
</script>

<template>
  <div class="page video-page">
    <div v-if="loading" class="empty">正在加载视频……</div>
    <p v-else-if="error" class="error">{{ error }}</p>

    <template v-else-if="video">
      <p v-if="statusText" class="notice">{{ statusText }}</p>

      <section class="video-main">
        <div class="player-shell">
          <video
            ref="player"
            :src="video.playUrl || video.videoUrl"
            controls
            playsinline
            @loadedmetadata="resumeProgress"
            @play="onPlay"
            @pause="onPause"
            @timeupdate="syncDanmaku"
            @seeked="syncDanmaku"
          ></video>
          <div v-if="danmakuEnabled" class="danmaku-layer" aria-hidden="true">
            <span
              v-for="item in activeDanmaku"
              :key="item.uid"
              class="danmaku-item"
              :style="{
                top: (6 + item.track * 14) + '%',
                color: item.color,
                animationPlayState: videoPlaying ? 'running' : 'paused'
              }"
            >{{ item.content }}</span>
          </div>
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

        <div v-if="video.status === 1" class="danmaku-bar">
          <button class="secondary-button danmaku-toggle" type="button" @click="toggleDanmaku">
            {{ danmakuEnabled ? '关闭弹幕' : '开启弹幕' }}
          </button>
          <input
            v-model="danmakuText"
            maxlength="100"
            :placeholder="auth.user ? '发一条友善的弹幕，按回车发送' : '登录后可以发送弹幕'"
            @keyup.enter="sendDanmaku"
          />
          <div class="color-picker" aria-label="弹幕颜色">
            <button
              v-for="color in DANMAKU_COLORS"
              :key="color.value"
              class="color-dot"
              :class="{ active: danmakuColor === color.value }"
              :style="{ background: '#' + color.value.toString(16).padStart(6, '0') }"
              :title="color.label"
              type="button"
              @click="danmakuColor = color.value"
            ></button>
          </div>
          <button class="primary-button" type="button" :disabled="danmakuBusy || !danmakuText.trim()" @click="sendDanmaku">发送</button>
        </div>

        <div v-if="video.tags && video.tags.length" class="tag-row" aria-label="视频标签">
          <RouterLink v-for="tag in video.tags" :key="tag.id" class="tag-chip" :to="{ path: '/', query: { tagId: tag.id } }">#{{ tag.name }}</RouterLink>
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
            <RouterLink class="author-link" :to="`/user/${video.authorId}`">{{ video.authorName }}</RouterLink>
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
            <RouterLink class="avatar" :to="`/user/${comment.userId}`">
              <img v-if="comment.avatar" :src="comment.avatar" :alt="comment.nickname" />
              <template v-else>{{ comment.nickname.slice(0, 1) }}</template>
            </RouterLink>
            <div class="comment-body">
              <RouterLink class="comment-author" :to="`/user/${comment.userId}`">{{ comment.nickname }}</RouterLink>
              <p>{{ comment.content }}</p>
              <div class="comment-footer">
                <time>{{ formatTime(comment.createTime) }}</time>
                <button
                  v-if="auth.user && video.status === 1"
                  class="link-button"
                  type="button"
                  @click="comment.showReplyBox = !comment.showReplyBox"
                >回复</button>
                <button v-if="canDeleteComment(comment)" class="link-button danger" type="button" @click="removeComment(comment)">删除</button>
              </div>

              <form v-if="comment.showReplyBox" class="reply-box" @submit.prevent="submitReply(comment)">
                <input
                  v-model="comment.replyText"
                  maxlength="500"
                  :placeholder="`回复 @${comment.nickname}`"
                />
                <button class="secondary-button" type="submit" :disabled="comment.replyBusy || !comment.replyText.trim()">发布</button>
              </form>

              <div v-if="comment.replyCount > 0 || comment.repliesExpanded" class="replies">
                <button v-if="!comment.repliesExpanded" class="link-button expand" type="button" @click="toggleReplies(comment)">
                  展开 {{ comment.replyCount }} 条回复
                </button>
                <template v-else>
                  <div v-if="comment.repliesLoading" class="empty">正在加载回复……</div>
                  <div v-else-if="!comment.replies.length" class="empty">暂无回复。</div>
                  <article v-for="reply in comment.replies" :key="reply.id" class="reply-item">
                    <RouterLink class="avatar small" :to="`/user/${reply.userId}`">
                      <img v-if="reply.avatar" :src="reply.avatar" :alt="reply.nickname" />
                      <template v-else>{{ reply.nickname.slice(0, 1) }}</template>
                    </RouterLink>
                    <div class="reply-body">
                      <RouterLink class="comment-author" :to="`/user/${reply.userId}`">{{ reply.nickname }}</RouterLink>
                      <p>{{ reply.content }}</p>
                      <div class="comment-footer">
                        <time>{{ formatTime(reply.createTime) }}</time>
                        <button
                          v-if="auth.user && video.status === 1"
                          class="link-button"
                          type="button"
                          @click="reply.showReplyBox = !reply.showReplyBox"
                        >回复</button>
                        <button v-if="canDeleteComment(reply)" class="link-button danger" type="button" @click="removeReply(comment, reply)">删除</button>
                      </div>
                      <span v-if="reply.replyToNickname && reply.replyToUserId !== comment.userId" class="reply-target">
                        回复 @{{ reply.replyToNickname }}
                      </span>
                      <form v-if="reply.showReplyBox" class="reply-box nested" @submit.prevent="submitReply(comment, reply)">
                        <input
                          v-model="reply.replyText"
                          maxlength="500"
                          :placeholder="`回复 @${reply.nickname}`"
                        />
                        <button class="secondary-button" type="submit" :disabled="reply.replyBusy || !reply.replyText.trim()">发布</button>
                      </form>
                    </div>
                  </article>
                  <div class="reply-actions">
                    <button
                      v-if="comment.replies.length < comment.replyCount"
                      class="link-button expand"
                      type="button"
                      :disabled="comment.repliesLoading"
                      @click="moreReplies(comment)"
                    >加载更多回复</button>
                    <button class="link-button" type="button" @click="comment.repliesExpanded = false">收起回复</button>
                  </div>
                </template>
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
.player-shell { position: relative; overflow: hidden; border-radius: 16px; background: #000; box-shadow: 0 18px 44px rgba(0,0,0,.16); }
.player-shell video { display: block; width: 100%; max-height: 68vh; aspect-ratio: 16 / 9; }
.danmaku-layer { position: absolute; inset: 0; overflow: hidden; pointer-events: none; }
.danmaku-item { position: absolute; left: 100%; white-space: nowrap; font-size: 1.05rem; font-weight: 800; text-shadow: 0 1px 3px rgba(0,0,0,.8); animation: danmaku-scroll 8s linear forwards; }
@keyframes danmaku-scroll {
  from { transform: translateX(0); }
  to { transform: translateX(calc(-100vw - 100%)); }
}
.danmaku-bar { display: flex; align-items: center; gap: 10px; margin: 18px 0 4px; }
.danmaku-bar input { flex: 1; min-width: 0; padding: 9px 12px; border: 1px solid #d8dadd; border-radius: 9px; }
.danmaku-toggle { flex: 0 0 auto; }
.color-picker { display: flex; gap: 6px; }
.color-dot { width: 20px; height: 20px; border: 2px solid #fff; border-radius: 50%; box-shadow: 0 0 0 1px #d8dadd; }
.color-dot.active { box-shadow: 0 0 0 2px #0f0f0f; }
@media (max-width: 640px) { .danmaku-bar { flex-wrap: wrap; } .danmaku-bar input { flex-basis: 100%; order: -1; } }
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
.link-button.expand { color: #065fd4; font-weight: 700; }
.tag-row { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
.tag-chip { padding: 4px 12px; border-radius: 999px; background: #f2f3f5; color: #61666d; font-size: .82rem; }
.tag-chip:hover { color: #c42d56; background: #fff0f5; }
.author-link { color: #fb7299; font-weight: 800; }
.comment-author { color: #61666d; font-weight: 700; }
.comment-author:hover { color: #fb7299; }
a.avatar, a.avatar.small { text-decoration: none; }
.reply-box { display: flex; gap: 10px; margin-top: 10px; }
.reply-box input { flex: 1; padding: 9px 12px; border: 1px solid #d8dadd; border-radius: 9px; }
.reply-box.nested { margin-top: 8px; }
.reply-target { display: inline-block; margin-top: 2px; color: #9499a0; font-size: .82rem; }
.replies { margin-top: 12px; padding-left: 12px; border-left: 2px solid #eceef1; }
.reply-item { display: flex; gap: 10px; padding: 10px 0; }
.reply-body { min-width: 0; flex: 1; }
.reply-body p { margin: 6px 0; line-height: 1.6; white-space: pre-wrap; }
.reply-actions { display: flex; gap: 14px; margin-top: 6px; }
@media (max-width: 640px) { .comment-form { flex-direction: column; } }
</style>
