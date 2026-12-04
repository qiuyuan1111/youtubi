<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api, { errorMessage } from '../api'
import TagPicker from '../components/TagPicker.vue'

const route = useRoute()
const router = useRouter()
const categories = ref([])
const tags = ref([])
const selectedTags = ref([])
const video = ref(null)
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const form = reactive({ title: '', description: '', categoryId: '' })

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [categoriesResponse, tagsResponse, videoResponse] = await Promise.all([
      api.get('/categories'),
      api.get('/tags'),
      api.get(`/videos/${route.params.id}`)
    ])
    categories.value = categoriesResponse.data
    tags.value = tagsResponse.data
    video.value = videoResponse.data
    form.title = videoResponse.data.title
    form.description = videoResponse.data.description || ''
    form.categoryId = videoResponse.data.categoryId
    selectedTags.value = (videoResponse.data.tags || []).map(tag => tag.id)
  } catch (exception) {
    error.value = errorMessage(exception)
  } finally {
    loading.value = false
  }
}

async function submit() {
  saving.value = true
  error.value = ''
  try {
    await api.put(`/videos/${route.params.id}`, {
      title: form.title,
      description: form.description,
      categoryId: form.categoryId,
      tagIds: selectedTags.value
    })
    router.push(`/video/${route.params.id}`)
  } catch (exception) {
    error.value = errorMessage(exception)
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="card form-card edit-card">
    <h1>编辑视频</h1>
    <p v-if="loading" class="muted">正在加载……</p>
    <p v-else-if="error && !video" class="error">{{ error }}</p>

    <template v-else-if="video">
      <p v-if="video.status !== 1" class="notice">
        当前状态：{{ video.status === 0 ? '待审核' : '已下架' }}。修改内容不会自动重新发布。
      </p>
      <form @submit.prevent="submit">
        <div class="field">
          <label for="title">视频标题</label>
          <input id="title" v-model.trim="form.title" maxlength="100" required />
        </div>
        <div class="field">
          <label for="category">视频分类</label>
          <select id="category" v-model="form.categoryId" required>
            <option v-for="category in categories" :key="category.id" :value="category.id">{{ category.name }}</option>
          </select>
        </div>
        <div class="field">
          <label for="description">视频简介</label>
          <textarea id="description" v-model="form.description" maxlength="2000"></textarea>
        </div>
        <div class="field">
          <TagPicker v-model="selectedTags" :tags="tags" />
        </div>
        <p v-if="error" class="error">{{ error }}</p>
        <div class="form-actions">
          <button class="primary-button" type="submit" :disabled="saving">{{ saving ? '保存中……' : '保存修改' }}</button>
          <RouterLink class="secondary-button" :to="`/video/${route.params.id}`">取消</RouterLink>
        </div>
      </form>
    </template>
  </section>
</template>

<style scoped>
.edit-card { width: min(720px, calc(100% - 40px)); }
.notice { padding: 12px 14px; border-radius: 9px; color: #8a5a00; background: #fff7e6; }
.form-actions { display: flex; align-items: center; gap: 10px; }
</style>
