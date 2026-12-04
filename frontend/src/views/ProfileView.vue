<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api, { errorMessage } from '../api'
import { auth, logout, updateUser } from '../auth'

const route = useRoute()
const router = useRouter()

const tab = ref('videos')
const items = ref([])
const page = ref(0)
const totalPages = ref(0)
const loading = ref(false)
const error = ref('')
const success = ref('')

const editingProfile = ref(false)
const savingProfile = ref(false)
const profileForm = reactive({ nickname: '', introduction: '' })
const avatarFile = ref(null)

const showPassword = ref(false)
const savingPassword = ref(false)
const passwordForm = reactive({ oldPassword: '', newPassword: '' })

const PAGE_SIZE = 10

async function load(nextTab = tab.value, nextPage = 0) {
  tab.value = nextTab
  page.value = nextPage
  loading.value = true
  error.value = ''
  try {
    const path = nextTab === 'videos' ? '/users/me/videos'
      : nextTab === 'favorites' ? '/users/me/favorites'
      : nextTab === 'history' ? '/users/me/history'
      : nextTab === 'following' ? '/users/me/following'
      : '/users/me/followers'
    const { data } = await api.get(path, { params: { page: nextPage, size: PAGE_SIZE } })
    items.value = data.content
    page.value = data.page
    totalPages.value = data.totalPages
  } catch (exception) {
    error.value = errorMessage(exception)
  } finally {
    loading.value = false
  }
}

function openProfileEditor() {
  profileForm.nickname = auth.user?.nickname || ''
  profileForm.introduction = auth.user?.introduction || ''
  avatarFile.value = null
  editingProfile.value = true
  showPassword.value = false
  success.value = ''
}

function selectAvatar(event) {
  avatarFile.value = event.target.files[0] || null
}

async function saveProfile() {
  if (!profileForm.nickname.trim()) {
    error.value = '昵称不能为空'
    return
  }
  savingProfile.value = true
  error.value = ''
  try {
    if (avatarFile.value) {
      const form = new FormData()
      form.append('avatar', avatarFile.value)
      const { data } = await api.post('/users/me/avatar', form, { timeout: 0 })
      updateUser(data)
    }
    const { data } = await api.put('/users/me', {
      nickname: profileForm.nickname.trim(),
      introduction: profileForm.introduction
    })
    updateUser(data)
    editingProfile.value = false
    avatarFile.value = null
    success.value = '个人资料已更新'
  } catch (exception) {
    error.value = errorMessage(exception)
  } finally {
    savingProfile.value = false
  }
}

async function savePassword() {
  if (passwordForm.newPassword.length < 6) {
    error.value = '新密码至少需要 6 个字符'
    return
  }
  savingPassword.value = true
  error.value = ''
  try {
    await api.put('/users/me/password', { ...passwordForm })
    passwordForm.oldPassword = ''
    passwordForm.newPassword = ''
    showPassword.value = false
    success.value = '密码已修改，请使用新密码重新登录'
    setTimeout(() => {
      logout()
      router.replace('/login')
    }, 900)
  } catch (exception) {
    error.value = errorMessage(exception)
  } finally {
    savingPassword.value = false
  }
}

async function removeVideo(id) {
  if (!confirm('确认删除这个视频吗？相关评论、点赞和收藏也会被删除。')) return
  error.value = ''
  try {
    await api.delete(`/videos/${id}`)
    const nextPage = items.value.length === 1 && page.value > 0 ? page.value - 1 : page.value
    await load(tab.value, nextPage)
  } catch (exception) {
    error.value = errorMessage(exception)
  }
}

function statusText(status) {
  return status === 1 ? '已发布' : status === 2 ? '已下架' : '待审核'
}

function statusClass(status) {
  return status === 1 ? 'published' : status === 2 ? 'hidden' : 'pending'
}

function formatDate(value) {
  return value ? new Date(value).toLocaleString('zh-CN') : ''
}

onMounted(() => {
  profileForm.nickname = auth.user?.nickname || ''
  profileForm.introduction = auth.user?.introduction || ''
  if (route.query.uploaded) {
    success.value = '视频已提交，管理员审核通过后即可公开展示。'
    router.replace({ path: '/profile' })
  }
  load()
})
</script>

<template>
  <div class="page profile-page">
    <section class="profile-banner">
      <div class="big-avatar">
        <img v-if="auth.user.avatar" :src="auth.user.avatar" :alt="auth.user.nickname" />
        <template v-else>{{ auth.user.nickname.slice(0, 1) }}</template>
      </div>
      <div class="banner-copy">
        <h1>{{ auth.user.nickname }}</h1>
        <p>@{{ auth.user.username }} · {{ auth.user.introduction || '这个人还没有填写个人简介' }}</p>
      </div>
      <div class="banner-actions">
        <button class="secondary-button" type="button" @click="openProfileEditor">编辑资料</button>
        <button class="secondary-button" type="button" @click="showPassword = !showPassword; editingProfile = false">修改密码</button>
      </div>
    </section>

    <p v-if="success" class="success">{{ success }}</p>
    <p v-if="error" class="error">{{ error }}</p>

    <form v-if="editingProfile" class="card edit-card" @submit.prevent="saveProfile">
      <h2>编辑个人资料</h2>
      <div class="field">
        <label for="nickname">昵称</label>
        <input id="nickname" v-model.trim="profileForm.nickname" maxlength="30" required />
      </div>
      <div class="field">
        <label for="introduction">个人简介</label>
        <textarea id="introduction" v-model="profileForm.introduction" maxlength="255" placeholder="介绍一下你自己"></textarea>
      </div>
      <div class="field">
        <label for="avatar">头像（可选）</label>
        <input id="avatar" type="file" accept="image/jpeg,image/png,image/webp" @change="selectAvatar" />
      </div>
      <div class="form-actions">
        <button class="primary-button" type="submit" :disabled="savingProfile">{{ savingProfile ? '保存中……' : '保存' }}</button>
        <button class="secondary-button" type="button" @click="editingProfile = false">取消</button>
      </div>
    </form>

    <form v-if="showPassword" class="card edit-card" @submit.prevent="savePassword">
      <h2>修改密码</h2>
      <div class="field">
        <label for="oldPassword">原密码</label>
        <input id="oldPassword" v-model="passwordForm.oldPassword" type="password" required autocomplete="current-password" />
      </div>
      <div class="field">
        <label for="newPassword">新密码</label>
        <input id="newPassword" v-model="passwordForm.newPassword" type="password" minlength="6" maxlength="50" required autocomplete="new-password" />
      </div>
      <div class="form-actions">
        <button class="primary-button" type="submit" :disabled="savingPassword">{{ savingPassword ? '提交中……' : '确认修改' }}</button>
        <button class="secondary-button" type="button" @click="showPassword = false">取消</button>
      </div>
    </form>

    <div class="tabs">
      <button :class="{ active: tab === 'videos' }" @click="load('videos', 0)">我的投稿</button>
      <button :class="{ active: tab === 'favorites' }" @click="load('favorites', 0)">我的收藏</button>
      <button :class="{ active: tab === 'history' }" @click="load('history', 0)">观看历史</button>
      <button :class="{ active: tab === 'following' }" @click="load('following', 0)">我的关注</button>
      <button :class="{ active: tab === 'followers' }" @click="load('followers', 0)">我的粉丝</button>
    </div>

    <div v-if="loading" class="empty">正在加载……</div>
    <div v-else-if="!items.length" class="empty">这里暂时没有内容。</div>

    <div v-else-if="tab === 'following' || tab === 'followers'" class="user-list">
      <RouterLink v-for="user in items" :key="user.id" class="user-row card" :to="`/user/${user.id}`">
        <div class="row-avatar">
          <img v-if="user.avatar" :src="user.avatar" :alt="user.nickname" />
          <template v-else>{{ user.nickname.slice(0, 1) }}</template>
        </div>
        <div class="user-copy">
          <strong>{{ user.nickname }}</strong>
          <p class="muted">{{ user.introduction || '这个人还没有填写个人简介' }}</p>
        </div>
        <time class="muted">{{ tab === 'following' ? '关注于' : '来自' }} {{ formatDate(user.followedAt) }}</time>
      </RouterLink>
    </div>

    <div v-else class="profile-list">
      <article v-for="item in items" :key="item.id" class="profile-item card">
        <RouterLink class="thumb" :to="`/video/${item.id}`">
          <img v-if="item.coverUrl" :src="item.coverUrl" :alt="item.title" />
          <div v-else class="cover-placeholder">B站 Mini</div>
        </RouterLink>
        <div class="item-content">
          <div class="item-title-row">
            <RouterLink :to="`/video/${item.id}`"><h2>{{ item.title }}</h2></RouterLink>
            <span v-if="tab === 'videos'" class="status-pill" :class="statusClass(item.status)">{{ statusText(item.status) }}</span>
          </div>
          <p class="muted">{{ item.viewCount }} 播放 · {{ item.likeCount }} 点赞 · {{ formatDate(item.watchTime || item.createTime) }}</p>
          <p v-if="item.progress" class="muted">上次看到 {{ item.progress }} 秒</p>
          <div v-if="tab === 'videos'" class="item-actions">
            <RouterLink class="edit-button" :to="`/video/${item.id}/edit`">编辑</RouterLink>
            <button class="delete-button" type="button" @click="removeVideo(item.id)">删除投稿</button>
          </div>
        </div>
      </article>
    </div>

    <div v-if="totalPages > 1" class="pager">
      <button class="secondary-button" :disabled="page === 0" @click="load(tab, page - 1)">上一页</button>
      <span>第 {{ page + 1 }} / {{ totalPages }} 页</span>
      <button class="secondary-button" :disabled="page + 1 >= totalPages" @click="load(tab, page + 1)">下一页</button>
    </div>
  </div>
</template>

<style scoped>
.profile-page { width: min(980px, calc(100% - 40px)); }
.profile-banner { display: flex; align-items: center; gap: 20px; padding: 30px 4px; border-bottom: 1px solid #e5e5e5; color: #0f0f0f; background: #fff; }
.banner-copy { flex: 1; min-width: 0; }
.profile-banner h1 { margin: 0 0 8px; }
.profile-banner p { margin: 0; color: #606060; }
.banner-actions { display: flex; gap: 10px; flex-wrap: wrap; justify-content: flex-end; }
.big-avatar { width: 72px; height: 72px; flex: 0 0 72px; display: grid; place-items: center; overflow: hidden; border-radius: 50%; color: #fff; background: #606060; font-size: 1.8rem; font-weight: 800; }
.big-avatar img { width: 100%; height: 100%; object-fit: cover; }
.edit-card { margin-top: 20px; }
.edit-card h2 { margin-top: 0; }
.form-actions { display: flex; gap: 10px; }
.tabs { display: flex; gap: 8px; margin: 26px 0 18px; border-bottom: 1px solid #e3e5e7; }
.tabs button { padding: 12px 18px; border: 0; border-bottom: 3px solid transparent; background: none; color: #61666d; }
.tabs button.active { color: #0f0f0f; border-bottom-color: #0f0f0f; font-weight: 800; }
.user-list { display: grid; gap: 10px; }
.user-row { display: flex; align-items: center; gap: 14px; padding: 14px 18px; color: inherit; }
.row-avatar { flex: 0 0 44px; width: 44px; height: 44px; display: grid; place-items: center; overflow: hidden; border-radius: 50%; color: #fff; background: #606060; font-weight: 800; }
.row-avatar img { width: 100%; height: 100%; object-fit: cover; }
.user-copy { flex: 1; min-width: 0; }
.user-copy strong { display: block; margin-bottom: 2px; }
.user-copy p { margin: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.user-row time { flex: 0 0 auto; font-size: .8rem; }
.profile-list { display: grid; gap: 15px; }
.profile-item { display: flex; gap: 20px; padding: 18px; }
.thumb { flex: 0 0 240px; overflow: hidden; aspect-ratio: 16 / 9; border-radius: 12px; background: #eef0f4; }
.thumb img { width: 100%; height: 100%; object-fit: cover; }
.item-content { flex: 1; min-width: 0; }
.item-title-row { display: flex; align-items: center; gap: 10px; }
.item-content h2 { margin: 4px 0 12px; font-size: 1.15rem; }
.item-actions { display: flex; gap: 8px; margin-top: 12px; }
.status-pill { flex: 0 0 auto; padding: 3px 9px; border-radius: 12px; font-size: .72rem; font-weight: 750; }
.status-pill.published { color: #137a4b; background: #e9f8f0; }
.status-pill.pending { color: #8a5a00; background: #fff7e6; }
.status-pill.hidden { color: #a13a32; background: #fff0ee; }
.edit-button, .delete-button { padding: 8px 12px; border-radius: 8px; font-size: .85rem; font-weight: 650; }
.edit-button { color: #065fd4; background: #f2f7ff; }
.delete-button { border: 1px solid #ffb0c6; color: #c42d56; background: #fff5f8; }
@media (max-width: 760px) {
  .profile-banner { align-items: flex-start; flex-wrap: wrap; }
  .banner-actions { width: 100%; justify-content: flex-start; }
}
@media (max-width: 640px) {
  .profile-item { display: block; }
  .thumb { display: block; width: 100%; }
  .item-content { margin-top: 14px; }
}
</style>
