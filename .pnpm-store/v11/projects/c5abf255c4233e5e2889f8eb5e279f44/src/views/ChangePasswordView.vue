<script setup lang="ts">
import { reactive, ref } from 'vue'
import { apiFetch } from '@/services/auth'

const form = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const saving = ref(false)
const message = ref('')
const error = ref('')

async function submit() {
  message.value = ''
  error.value = ''
  if (!form.oldPassword || !form.newPassword || !form.confirmPassword) {
    error.value = '请完整填写密码信息'
    return
  }
  saving.value = true
  try {
    await apiFetch('/api/auth/password', { method: 'POST', body: JSON.stringify(form) })
    message.value = '密码修改成功，请妥善保管新密码'
    form.oldPassword = ''
    form.newPassword = ''
    form.confirmPassword = ''
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '密码修改失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="page-wrap">
    <header class="page-heading"><span class="eyebrow">ACCOUNT SECURITY</span><h1 class="page-title">修改密码</h1><p class="page-subtitle">定期更新密码，保护日报和业务数据安全。</p></header>
    <section class="password-card panel">
      <div class="password-intro"><div class="password-icon">锁</div><div><h2>设置新密码</h2><p>新密码至少 6 位，两次输入必须一致。</p></div></div>
      <p v-if="message" class="notice success">{{ message }}</p>
      <p v-if="error" class="notice error">{{ error }}</p>
      <form class="password-form" @submit.prevent="submit">
        <label class="floating-field"><input v-model="form.oldPassword" type="password" autocomplete="current-password" placeholder=" " /><span>旧密码</span></label>
        <label class="floating-field"><input v-model="form.newPassword" type="password" autocomplete="new-password" placeholder=" " /><span>新密码</span></label>
        <label class="floating-field"><input v-model="form.confirmPassword" type="password" autocomplete="new-password" placeholder=" " /><span>确认新密码</span></label>
        <button class="primary-button" type="submit" :disabled="saving">{{ saving ? '正在保存…' : '确认修改' }}</button>
      </form>
    </section>
  </div>
</template>

<style scoped>
.page-heading { margin-bottom: 20px; }.password-card { max-width: 680px; padding: 28px; }.password-intro { display: flex; align-items: center; gap: 14px; padding-bottom: 22px; border-bottom: 1px solid var(--line); }.password-icon { display: grid; width: 46px; height: 46px; place-items: center; border-radius: 10px; color: #fff; background: #3c8dbc; font-size: 13px; font-weight: 700; }.password-intro h2 { margin: 0; color: #293b54; font-size: 18px; }.password-intro p { margin: 4px 0 0; color: #8a97a8; font-size: 11px; }.password-form { display: grid; gap: 16px; margin-top: 24px; }.password-form label { color: #6e7d92; font-size: 11px; }.password-form input { display: block; margin-top: 7px; }.password-form button { width: max-content; min-width: 120px; margin-top: 3px; }.notice { margin: 18px 0 0; padding: 11px 14px; border-radius: 6px; font-size: 11px; }.notice.success { color: #147755; background: #e8f7f1; }.notice.error { color: #b74747; background: #fff0f0; }
.password-card { max-width: 780px; padding: 34px 38px 38px; border-top: 4px solid #3c8dbc; background: linear-gradient(145deg,#fff 0%,#f7fbff 100%); box-shadow: 0 10px 28px rgba(35,62,92,.09); }.password-intro { gap: 18px; padding-bottom: 26px; }.password-icon { width: 58px; height: 58px; border-radius: 14px; background: linear-gradient(145deg,#4b9bc8,#2c729e); box-shadow: 0 8px 18px rgba(52,123,166,.22); font-size: 16px; }.password-intro h2 { font-size: 22px; }.password-intro p { margin-top: 6px; font-size: 12px; }.password-form { grid-template-columns: 1fr 1fr; gap: 21px 18px; margin-top: 28px; }.password-form label:first-child { grid-column: span 2; }.password-form label { font-size: 12px; }.password-form input { height: 47px; margin-top: 8px; border-radius: 7px; font-size: 13px; }.password-form button { min-height: 45px; margin-top: 2px; padding: 0 24px; border-radius: 7px; font-size: 13px; }.notice { font-size: 12px; }
@media (max-width: 650px) { .password-card { padding: 24px 20px; }.password-form { grid-template-columns: 1fr; }.password-form label:first-child { grid-column: auto; } }
.floating-field { position: relative; display: block; padding: 0; color: #6b7b91 !important; }.floating-field input { width: 100%; padding: 19px 15px 5px; border: 1px solid #d7e2ed; border-radius: 10px; background: rgba(255,255,255,.82); transition: border-color .18s, box-shadow .18s, background .18s; }.floating-field span { position: absolute; top: 17px; left: 15px; color: #8b99aa; pointer-events: none; font-size: 13px; transition: top .15s, color .15s, font-size .15s; }.floating-field input:focus { border-color: #4c9ac6; background: #fff; box-shadow: 0 0 0 4px rgba(60,140,188,.11); }.floating-field input:focus + span,.floating-field input:not(:placeholder-shown) + span { top: 7px; color: #3c8dbc; font-size: 10px; font-weight: 700; }
</style>
