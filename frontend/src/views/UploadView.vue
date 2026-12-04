<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import api, { errorMessage } from '../api'

const router = useRouter()
const categories = ref([])
const tags = ref([])
const selectedTags = ref([])
const title = ref('')
const description = ref('')
const categoryId = ref('')
const videoFile = ref(null)
const coverFile = ref(null)
const loading = ref(false)
const progress = ref(0)
const error = ref('')

const MAX_VIDEO_BYTES = 500 * 1024 * 1024
const MAX_COVER_BYTES = 20 * 1024 * 1024
const VIDEO_EXTENSIONS = ['mp4', 'webm', 'mov', 'm4v']
const IMAGE_EXTENSIONS = ['jpg', 'jpeg', 'png', 'webp']

function extensionOf(name = '') {
  const index = name.lastIndexOf('.')
  return index < 0 ? '' : name.slice(index + 1).toLowerCase()
}

function validateVideo(file) {
  if (!file) return '请选择视频文件'
  if (!VIDEO_EXTENSIONS.includes(extensionOf(file.name))) return '仅支持 MP4、WebM、MOV 和 M4V 格式'
  if (file.size > MAX_VIDEO_BYTES) return '视频文件不能超过 500MB'
  return ''
}

function validateCover(file) {
  if (!file) return ''
  if (!IMAGE_EXTENSIONS.includes(extensionOf(file.name))) return '封面仅支持 JPG、PNG 和 WebP 格式'
  if (file.size > MAX_COVER_BYTES) return '封面图片不能超过 20MB'
  return ''
}

onMounted(async () => {
  try {
    const [categoriesResponse, tagsResponse] = await Promise.all([
      api.get('/categories'),
      api.get('/tags')
    ])
    categories.value = categoriesResponse.data
    if (categoriesResponse.data.length) categoryId.value = categoriesResponse.data[0].id
    tags.value = tagsResponse.data
  } catch (exception) {
    error.value = errorMessage(exception)
  }
})

function toggleTag(tag) {
  error.value = ''
  const index = selectedTags.value.indexOf(tag.id)
  if (index >= 0) {
    selectedTags.value.splice(index, 1)
  } else if (selectedTags.value.length >= 5) {
    error.value = '最多选择 5 个标签'
  } else {
    selectedTags.value.push(tag.id)
  }
}

function selectVideo(event) {
  videoFile.value = event.target.files[0] || null
}

function selectCover(event) {
  coverFile.value = event.target.files[0] || null
}

async function submit() {
  const videoError = validateVideo(videoFile.value)
  if (videoError) {
    error.value = videoError
    return
  }
  const coverError = validateCover(coverFile.value)
  if (coverError) {
    error.value = coverError
    return
  }
  loading.value = true
  progress.value = 0
  error.value = ''
  try {
    const form = new FormData()
    form.append('title', title.value)
    form.append('description', description.value)
    form.append('categoryId', categoryId.value)
    if (selectedTags.value.length) form.append('tagIds', selectedTags.value.join(','))
    form.append('video', videoFile.value)
    if (coverFile.value) form.append('cover', coverFile.value)
    await api.post('/videos', form, {
      timeout: 0,
      onUploadProgress: (event) => {
        if (event.total) progress.value = Math.round((event.loaded * 100) / event.total)
      }
    })
    router.push({ path: '/profile', query: { uploaded: 1 } })
  } catch (exception) {
    error.value = errorMessage(exception)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="card form-card upload-card">
    <h1>发布新视频</h1>
    <p class="muted">支持 MP4、WebM、MOV 和 M4V，单次上传最大 500MB。提交后需要管理员审核。</p>
    <form @submit.prevent="submit">
      <div class="field">
        <label for="title">视频标题</label>
        <input id="title" v-model.trim="title" maxlength="100" required placeholder="给视频起一个清晰的标题" />
      </div>
      <div class="field">
        <label for="category">视频分类</label>
        <select id="category" v-model="categoryId" required>
          <option v-for="category in categories" :key="category.id" :value="category.id">{{ category.name }}</option>
        </select>
      </div>
      <div class="field">
        <label for="description">视频简介</label>
        <textarea id="description" v-model.trim="description" maxlength="2000" placeholder="介绍一下视频内容"></textarea>
      </div>
      <div class="field">
        <label>标签（可选，最多 5 个）</label>
        <div class="tag-select">
          <button
            v-for="tag in tags"
            :key="tag.id"
            type="button"
            class="chip"
            :class="{ active: selectedTags.includes(tag.id) }"
            @click="toggleTag(tag)"
          >{{ tag.name }}</button>
        </div>
      </div>
      <div class="field">
        <label for="video">视频文件</label>
        <input id="video" type="file" accept="video/mp4,video/webm,video/quicktime,.m4v" required @change="selectVideo" />
      </div>
      <div class="field">
        <label for="cover">封面图片（可选）</label>
        <input id="cover" type="file" accept="image/jpeg,image/png,image/webp" @change="selectCover" />
      </div>
      <p v-if="error" class="error">{{ error }}</p>
      <div v-if="loading" class="upload-progress">
        <div class="progress-track"><div class="progress-bar" :style="{ width: progress + '%' }"></div></div>
        <span>{{ progress }}%</span>
      </div>
      <button class="primary-button" type="submit" :disabled="loading">
        {{ loading ? '正在上传，请稍候……' : '提交审核' }}
      </button>
    </form>
  </section>
</template>

<style scoped>
.upload-card { width: min(720px, calc(100% - 40px)); }
.upload-progress { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; color: #606060; font-size: .85rem; }
.tag-select { display: flex; flex-wrap: wrap; gap: 8px; }
</style>
