<script setup>
import AppIcon from './AppIcon.vue'
</script>
<template>
  <section class="auth-intro" aria-label="校园活动工作台介绍">
    <p class="eyebrow"><span class="small-dot"></span> CAMPUS EVENTS</p>
    <h2>下一场好活动，<br />从这里开始<span class="accent-dot">。</span></h2>
    <p class="auth-description">为班级与社团准备活动，把想法存成草稿，<br class="desktop-break" />准备好后，再分享给每一位同学。</p>
    <div class="auth-visual" aria-hidden="true">
      <div class="visual-orbit orbit-one"></div><div class="visual-orbit orbit-two"></div>
      <div class="visual-calendar"><AppIcon name="calendar" :size="50" /><span>让相聚，井井有条</span><div class="calendar-lines"><i></i><i></i><i></i><i></i><i></i><i></i></div></div>
      <div class="visual-tag tag-draft"><AppIcon name="file" :size="16" /> 记录一个想法</div>
      <div class="visual-tag tag-ready"><span class="icon-circle"><AppIcon name="check" :size="14" /></span> 准备好了，就出发</div>
    </div>
    <div class="auth-principles"><span><AppIcon name="lock" :size="15" /> 草稿仅本人可见</span><span><AppIcon name="globe" :size="15" /> 发布后分享详情</span></div>
  </section>
</template>
