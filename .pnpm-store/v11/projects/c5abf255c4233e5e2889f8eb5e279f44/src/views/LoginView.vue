<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { homePathForRole, login } from '@/services/auth'

const router = useRouter()
const form = reactive({ username: '', password: '' })
const loading = ref(false)
const error = ref('')
const showPassword = ref(false)

async function submit() {
  error.value = ''
  if (!form.username.trim() || !form.password) {
    error.value = '请输入账号和密码'
    return
  }

  loading.value = true
  try {
    const session = await login(form)
    await router.replace(homePathForRole(session.role))
  } catch (err) {
    error.value = err instanceof Error ? err.message : '登录失败，请稍后重试'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <main class="login-page">
    <section class="login-story">
      <div class="story-brand"><span>日</span> 日报管理系统</div>
      <div class="story-copy">
        <p class="eyebrow">DAILY REPORT MANAGEMENT</p>
        <h1>让每一份进展<br />都清晰可见</h1>
        <p>统一收集业务日报，串联团队进展与经营数据，让汇报更高效、决策更及时。</p>
        <div class="story-metrics">
          <div><strong>3</strong><span>角色工作台</span></div>
          <div><strong>1</strong><span>统一数据入口</span></div>
          <div><strong>∞</strong><span>持续可追溯</span></div>
        </div>
      </div>
      <span class="story-foot">内部业务管理平台 · 安全登录</span>
      <i class="orb orb-one"></i><i class="orb orb-two"></i>
    </section>

    <section class="login-form-side">
      <form class="login-card" @submit.prevent="submit">
        <div class="mobile-brand"><span>日</span> 日报管理系统</div>
        <p class="eyebrow">WELCOME BACK</p>
        <h2>登录工作台</h2>
        <p class="form-intro">请输入分配给您的账号，系统将自动进入对应角色页面。</p>

        <label>
          <span>登录账号</span>
          <div class="input-wrap">
            <b>账</b>
            <input v-model="form.username" autocomplete="username" placeholder="请输入账号" />
          </div>
        </label>

        <label>
          <span>登录密码</span>
          <div class="input-wrap">
            <b>密</b>
            <input v-model="form.password" :type="showPassword ? 'text' : 'password'" autocomplete="current-password" placeholder="请输入密码" />
            <button type="button" class="show-password" @click="showPassword = !showPassword">{{ showPassword ? '隐藏' : '显示' }}</button>
          </div>
        </label>

        <p v-if="error" class="error-message">{{ error }}</p>
        <button class="login-button" type="submit" :disabled="loading">{{ loading ? '正在登录…' : '登 录' }}<span>→</span></button>

      </form>
    </section>
  </main>
</template>

<style scoped>
.login-page { display: grid; min-height: 100vh; grid-template-columns: minmax(420px, .95fr) minmax(480px, 1.05fr); background: white; }
.login-story { position: relative; display: flex; overflow: hidden; flex-direction: column; justify-content: space-between; padding: 46px clamp(42px, 6vw, 86px); color: white; background: radial-gradient(circle at 12% 80%, rgba(62,128,246,.33), transparent 34%), linear-gradient(145deg, #0d2b56, #164a91); }
.story-brand, .mobile-brand { display: flex; align-items: center; gap: 11px; font-weight: 700; letter-spacing: .08em; }
.story-brand span, .mobile-brand span { display: grid; width: 38px; height: 38px; place-items: center; border-radius: 11px; background: #3479ed; box-shadow: 0 8px 20px rgba(1,20,57,.24); }
.story-copy { position: relative; z-index: 2; max-width: 520px; }
.story-copy .eyebrow { color: #7fb2ff; }
.story-copy h1 { margin: 0; font-size: clamp(44px, 5.6vw, 72px); line-height: 1.16; letter-spacing: -.04em; }
.story-copy > p:not(.eyebrow) { max-width: 470px; margin: 26px 0 0; color: #b7ccec; font-size: 16px; line-height: 1.9; }
.story-metrics { display: flex; gap: clamp(24px, 4vw, 54px); margin-top: 52px; }
.story-metrics div { display: flex; flex-direction: column; }
.story-metrics strong { font-family: Georgia, serif; font-size: 28px; }
.story-metrics span { margin-top: 3px; color: #8faed7; font-size: 11px; }
.story-foot { position: relative; z-index: 2; color: #7399c9; font-size: 11px; letter-spacing: .08em; }
.orb { position: absolute; border: 1px solid rgba(255,255,255,.08); border-radius: 50%; }
.orb-one { right: -130px; bottom: 80px; width: 370px; height: 370px; }
.orb-two { right: 56px; bottom: 230px; width: 130px; height: 130px; background: rgba(255,255,255,.025); }
.login-form-side { display: grid; place-items: center; padding: 48px; }
.login-card { width: min(100%, 430px); }
.mobile-brand { display: none; margin-bottom: 45px; color: #18365f; }
.mobile-brand span { color: white; }
.login-card h2 { margin: 0; color: #182842; font-size: 34px; letter-spacing: -.02em; }
.form-intro { margin: 12px 0 34px; color: #8490a3; font-size: 13px; line-height: 1.7; }
label { display: block; margin-top: 20px; }
label > span { display: block; margin-bottom: 9px; color: #40506a; font-size: 13px; font-weight: 700; }
.input-wrap { display: flex; height: 52px; align-items: center; gap: 12px; padding: 0 14px; border: 1px solid #dfe5ee; border-radius: 10px; background: #fbfcfe; transition: .18s ease; }
.input-wrap:focus-within { border-color: #4f86e8; background: white; box-shadow: 0 0 0 4px rgba(37,99,235,.08); }
.input-wrap b { display: grid; width: 25px; height: 25px; place-items: center; border-radius: 7px; color: #4771b3; background: #eaf1fb; font-size: 10px; }
.input-wrap input { min-width: 0; flex: 1; border: 0; outline: 0; color: #1e2e49; background: transparent; }
.input-wrap input::placeholder { color: #aab3c1; }
.show-password { color: #5473a1; background: transparent; cursor: pointer; font-size: 11px; }
.error-message { margin: 14px 0 -5px; color: #d44848; font-size: 12px; }
.login-button { display: flex; width: 100%; height: 52px; align-items: center; justify-content: center; gap: 12px; margin-top: 28px; border-radius: 10px; color: white; background: linear-gradient(90deg, #215cc2, #2f73e7); box-shadow: 0 12px 24px rgba(37,99,235,.24); cursor: pointer; font-weight: 700; }
.login-button span { font-size: 20px; }
.login-button:disabled { opacity: .65; cursor: wait; }
@media (max-width: 880px) {
  .login-page { grid-template-columns: 1fr; background: linear-gradient(180deg, #eef4ff, #fff 42%); }
  .login-story { display: none; }
  .login-form-side { padding: 35px 22px; }
  .mobile-brand { display: flex; }
}
</style>
