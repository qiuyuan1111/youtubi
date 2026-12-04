<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api, { errorMessage } from '../api'
import { saveAuth } from '../auth'

const router = useRouter()
const route = useRoute()
const mode = ref('login')
const username = ref('')
const password = ref('')
const nickname = ref('')
const loading = ref(false)
const error = ref('')

async function submit() {
  error.value = ''
  loading.value = true
  try {
    const url = mode.value === 'login' ? '/auth/login' : '/auth/register'
    const payload = { username: username.value, password: password.value }
    if (mode.value === 'register') payload.nickname = nickname.value
    const { data } = await api.post(url, payload)
    saveAuth(data)
    router.push(route.query.redirect || '/')
  } catch (exception) {
    error.value = errorMessage(exception)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="card form-card">
    <h1>{{ mode === 'login' ? '登录 B站 Mini' : '创建账号' }}</h1>
    <p class="muted">登录后即可投稿、点赞、收藏和评论。</p>

    <form @submit.prevent="submit">
      <div class="field">
        <label for="username">用户名</label>
        <input id="username" v-model.trim="username" minlength="3" maxlength="20" required autocomplete="username" />
      </div>
      <div v-if="mode === 'register'" class="field">
        <label for="nickname">昵称</label>
        <input id="nickname" v-model.trim="nickname" maxlength="30" required autocomplete="nickname" />
      </div>
      <div class="field">
        <label for="password">密码</label>
        <input id="password" v-model="password" type="password" minlength="6" maxlength="50" required autocomplete="current-password" />
      </div>
      <p v-if="error" class="error">{{ error }}</p>
      <button class="primary-button" type="submit" :disabled="loading">
        {{ loading ? '正在提交……' : mode === 'login' ? '登录' : '注册并登录' }}
      </button>
    </form>

    <button class="switch" type="button" @click="mode = mode === 'login' ? 'register' : 'login'; error = ''">
      {{ mode === 'login' ? '没有账号？立即注册' : '已有账号？返回登录' }}
    </button>
  </section>
</template>

<style scoped>
.switch { margin-top: 22px; padding: 0; border: 0; background: none; color: #065fd4; font-weight: 600; }
</style>

