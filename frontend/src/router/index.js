import { createRouter, createWebHashHistory } from 'vue-router'
import Layout from '@/layout/Layout.vue'

/**
 * 菜单即路由：一级菜单（分组）→ 二级菜单（页面）。hidden 的页面不出现在菜单里
 */
export const menus = [
  {
    title: '首页',
    icon: 'HomeFilled',
    path: '/home',
    component: () => import('@/views/home/HomeDashboard.vue')
  },
  {
    title: '知识库',
    icon: 'Collection',
    path: '/knowledge'
  },
  {
    title: '博主中心',
    icon: 'UserFilled',
    children: [
      { path: '/creators', title: '我的博主', icon: 'Avatar', component: () => import('@/views/creator/CreatorList.vue') },
      { path: '/tracks', title: '赛道分类', icon: 'CollectionTag', component: () => import('@/views/track/TrackList.vue') },
      { path: '/creators/:id', title: '博主详情', hidden: true, component: () => import('@/views/creator/CreatorDetail.vue') }
    ]
  },
  {
    title: '视频分析',
    icon: 'VideoCamera',
    children: [
      { path: '/videos', title: '视频库', icon: 'Film', component: () => import('@/views/video/VideoList.vue') }
    ]
  },
  {
    title: '创作中心',
    icon: 'EditPen',
    children: [
      { path: '/creations', title: '创作记录', icon: 'EditPen', component: () => import('@/views/skill/CreationList.vue') }
    ]
  },
  {
    title: '任务中心',
    icon: 'Monitor',
    children: [
      { path: '/tasks', title: '任务管理', icon: 'List', component: () => import('@/views/task/TaskList.vue') }
    ]
  },
  {
    title: '系统设置',
    icon: 'Setting',
    children: [
      { path: '/models', title: '模型管理', icon: 'Cpu', component: () => import('@/views/system/ModelList.vue') },
      { path: '/accounts', title: '抖音账号', icon: 'Iphone', component: () => import('@/views/system/AccountList.vue') },
      { path: '/settings', title: '分析参数', icon: 'Tools', component: () => import('@/views/system/SettingForm.vue') }
    ]
  }
]

const routes = [
  {
    path: '/knowledge/:documentId?',
    component: () => import('@/views/knowledge/KnowledgeWorkspace.vue'),
    meta: { title: '知识库', fullscreen: true }
  },
  { path: '/skills', redirect: '/knowledge' },
  { path: '/skills/:id', redirect: (to) => `/knowledge/skill-${to.params.id}` },
  {
    path: '/',
    component: Layout,
    redirect: '/home',
    children: menus.flatMap((group) => group.children
      ? group.children.map((m) => ({
        path: m.path,
        component: m.component,
        meta: { title: m.title, group: group.title, hidden: m.hidden }
      }))
      : group.component ? [{ path: group.path, component: group.component, meta: { title: group.title } }] : []
    )
  },
  { path: '/:pathMatch(.*)*', redirect: '/home' }
]

const router = createRouter({ history: createWebHashHistory(), routes })

router.afterEach((to, from, failure) => {
  if (!failure && to.meta.fullscreen && from.matched.length && !from.meta.fullscreen) {
    try { sessionStorage.setItem('knowledge-return-path', from.fullPath) } catch { /* Navigation also works without browser storage. */ }
  }
  document.title = to.meta.title ? `${to.meta.title} - 博主蒸馏知识库` : '博主蒸馏知识库'
})

export default router
