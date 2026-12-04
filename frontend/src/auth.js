import { reactive } from 'vue'

const savedToken = localStorage.getItem('bili-mini-token') || ''

function readUser() {
  if (!savedToken) {
    localStorage.removeItem('bili-mini-user')
    return null
  }
  const raw = localStorage.getItem('bili-mini-user')
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch {
    localStorage.removeItem('bili-mini-user')
    return null
  }
}

export const auth = reactive({
  token: savedToken,
  user: readUser()
})

export function saveAuth(data) {
  auth.token = data.token
  updateUser(data.user)
  localStorage.setItem('bili-mini-token', data.token)
}

export function updateUser(user) {
  auth.user = user
  localStorage.setItem('bili-mini-user', JSON.stringify(user))
}

export function logout() {
  auth.token = ''
  auth.user = null
  localStorage.removeItem('bili-mini-token')
  localStorage.removeItem('bili-mini-user')
}
