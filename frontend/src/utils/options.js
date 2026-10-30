import { ref } from 'vue'
import { creatorApi, skillApi, trackApi } from '@/api'

/** 赛道下拉 */
export function useTrackOptions() {
  const tracks = ref([])
  const loadTracks = async () => {
    tracks.value = await trackApi.all()
  }
  return { tracks, loadTracks }
}

/** 博主下拉（最多 200 个） */
export function useCreatorOptions() {
  const creators = ref([])
  const loadCreators = async () => {
    creators.value = (await creatorApi.page({ pageNum: 1, pageSize: 200 })).rows
  }
  return { creators, loadCreators }
}

/** 技能下拉（最多 200 个） */
export function useSkillOptions() {
  const skills = ref([])
  const loadSkills = async () => {
    skills.value = (await skillApi.page({ pageNum: 1, pageSize: 200 })).rows
  }
  return { skills, loadSkills }
}
