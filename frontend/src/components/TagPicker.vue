<script setup>
import { computed, ref } from 'vue'

const props = defineProps({
  tags: { type: Array, default: () => [] },
  modelValue: { type: Array, default: () => [] },
  max: { type: Number, default: 5 },
  label: { type: String, default: '视频标签' }
})

const emit = defineEmits(['update:modelValue'])
const keyword = ref('')

const filteredTags = computed(() => {
  const value = keyword.value.trim().toLocaleLowerCase()
  if (!value) return props.tags
  return props.tags.filter(tag => tag.name.toLocaleLowerCase().includes(value))
})

function selected(id) {
  return props.modelValue.includes(id)
}

function toggle(tag) {
  const values = [...props.modelValue]
  const index = values.indexOf(tag.id)
  if (index >= 0) values.splice(index, 1)
  else if (values.length < props.max) values.push(tag.id)
  emit('update:modelValue', values)
}

function clear() {
  emit('update:modelValue', [])
}
</script>

<template>
  <div class="tag-picker">
    <div class="tag-picker-head">
      <div>
        <strong>{{ label }}</strong>
        <span>{{ modelValue.length }} / {{ max }} 已选</span>
      </div>
      <button v-if="modelValue.length" class="tag-clear" type="button" @click="clear">清空</button>
    </div>

    <div class="tag-search">
      <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="6.5" /><path d="m16 16 4 4" /></svg>
      <input v-model="keyword" type="search" placeholder="查找标签" aria-label="查找标签" />
    </div>

    <div class="tag-options" role="group" :aria-label="label">
      <button
        v-for="tag in filteredTags"
        :key="tag.id"
        type="button"
        class="tag-option"
        :class="{ selected: selected(tag.id) }"
        :aria-pressed="selected(tag.id)"
        :disabled="!selected(tag.id) && modelValue.length >= max"
        @click="toggle(tag)"
      >
        <span class="tag-check" aria-hidden="true">{{ selected(tag.id) ? '✓' : '+' }}</span>
        {{ tag.name }}
      </button>
      <p v-if="!filteredTags.length" class="tag-empty">没有匹配的标签</p>
    </div>
    <p class="tag-help">标签会用于内容筛选和搜索；修改已发布视频的标签后需要重新审核。</p>
  </div>
</template>

<style scoped>
.tag-picker { padding: 14px; border: 1px solid #d8dadd; border-radius: 12px; background: #fafafa; }
.tag-picker-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.tag-picker-head div { display: flex; align-items: baseline; gap: 10px; }
.tag-picker-head span { color: #757575; font-size: .85rem; }
.tag-clear { padding: 4px 0; border: 0; color: #065fd4; background: none; font-size: .88rem; font-weight: 650; }
.tag-search { height: 40px; margin: 12px 0; display: flex; align-items: center; gap: 8px; padding: 0 12px; border: 1px solid #c6c6c6; border-radius: 9px; background: #fff; }
.tag-search:focus-within { border-color: #1c62b9; box-shadow: 0 0 0 1px #1c62b9; }
.tag-search svg { width: 19px; fill: none; stroke: currentColor; stroke-width: 1.8; color: #606060; }
.tag-search input { min-width: 0; flex: 1; border: 0; outline: 0; background: transparent; }
.tag-options { display: flex; flex-wrap: wrap; gap: 8px; }
.tag-option { min-height: 38px; padding: 0 13px; display: inline-flex; align-items: center; gap: 7px; border: 1px solid transparent; border-radius: 9px; color: #303030; background: #ececec; font-size: .9rem; font-weight: 650; }
.tag-option:hover:not(:disabled) { background: #dfdfdf; }
.tag-option.selected { border-color: #fb7299; color: #c42d56; background: #fff0f5; }
.tag-option:disabled { opacity: .45; cursor: not-allowed; }
.tag-check { width: 18px; height: 18px; display: grid; place-items: center; border-radius: 50%; color: inherit; background: rgba(255,255,255,.8); font-size: .78rem; }
.tag-help, .tag-empty { margin: 10px 0 0; color: #757575; font-size: .84rem; line-height: 1.5; }
.tag-empty { width: 100%; }
</style>
